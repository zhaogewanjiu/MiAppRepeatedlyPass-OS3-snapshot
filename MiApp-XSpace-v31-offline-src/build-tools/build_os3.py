#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""OS3 Java-only 构建：把 25 处审计补丁合进上游源码，编译 bridge.apk。
不跑 native（OS3 无 libhyper_os_*），跳过 build_native.py。
"""
import os, shutil, subprocess, sys, zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BUILD = os.path.join(ROOT, "build")
SRC = os.path.join(ROOT, "src/main")
DEPS = os.path.join(ROOT, "deps")
ANDROID_JAR = os.path.join(DEPS, "android-classes.jar")
ANDROID_FULL = os.path.join(DEPS, "android-api35.jar")

def run(cmd, **kw):
    print("+", " ".join(cmd))
    subprocess.run(cmd, check=True, **kw)

def main():
    # 源码已含补丁，可直接编译

    # 2) 编译 Java（javac 17 目标，配合 libxposed api + android.jar）
    java_dir = os.path.join(SRC, "java")
    out = os.path.join(BUILD, "classes")
    if os.path.exists(out): shutil.rmtree(out)
    os.makedirs(out)
    # 依赖：libxposed api 的 classes.jar + android.jar
    api_jar = None
    for a in os.listdir(DEPS):
        if a.startswith("api-") or a == "api.aar":
            with zipfile.ZipFile(os.path.join(DEPS, a)) as z:
                for n in z.namelist():
                    if n.endswith("classes.jar"):
                        api_jar = os.path.join(DEPS, "api-classes.jar")
                        with open(api_jar, "wb") as f:
                            f.write(z.read(n))
                        break
    if not api_jar:
        print("API jar not found"); sys.exit(1)
    javas = []
    for root, _, files in os.walk(java_dir):
        for f in files:
            if f.endswith(".java"): javas.append(os.path.join(root, f))
    # 加上 BuildConfig（由 build.py 生成，我们手写一个）
    pkg = "io/github/isxlan0/miappxspace"
    cfg_dir = os.path.join(BUILD, "generated", pkg)
    os.makedirs(cfg_dir, exist_ok=True)
    with open(os.path.join(cfg_dir, "BuildConfig.java"), "w") as f:
        f.write("package io.github.isxlan0.miappxspace;\n\n"
                "final class BuildConfig {\n"
                "    static final String VERSION_NAME = \"1.1.8-os3\";\n"
                "    static final int VERSION_CODE = 11008;\n"
                "    static final String BUILD_ID = \"" + "x"*64 + "\";\n"
                "}\n")
    javas.append(os.path.join(cfg_dir, "BuildConfig.java"))
    # android.jar 用 -bootclasspath；libxposed 的 api + service + interface 全进 classpath
    extra = [os.path.join(DEPS, a) for a in os.listdir(DEPS) if a.endswith("-classes.jar")]
    print("CLASSPATH:", extra)
    # 不用 --release/-source/-target（那会强制 JDK 内置系统模块，忽略 android.jar）
    # android.jar 当作普通 classpath 即可解析 android.* import
    javac = os.path.join(os.environ["JAVA_HOME"], "bin", "javac") if os.environ.get("JAVA_HOME") else shutil.which("javac")
    if not javac:
        print("javac not found; install JDK 21 or set JAVA_HOME"); sys.exit(1)
    run([javac, "-J-Duser.language=en", "-encoding", "UTF-8",
         "-cp", os.pathsep.join([ANDROID_JAR] + extra), "-d", out] + javas)

    # 3) d8 转 dex
    dex_out = os.path.join(BUILD, "dex")
    if os.path.exists(dex_out): shutil.rmtree(dex_out)
    os.makedirs(dex_out)
    service_jar = None
    for a in os.listdir(DEPS):
        if a.startswith("service-") or a == "service.aar":
            with zipfile.ZipFile(os.path.join(DEPS, a)) as z:
                for n in z.namelist():
                    if n.endswith("classes.jar"):
                        service_jar = os.path.join(DEPS, "service-classes.jar")
                        with open(service_jar, "wb") as f:
                            f.write(z.read(n))
                        break
    interface_jar = None
    for a in os.listdir(DEPS):
        if a.startswith("interface-") or a == "interface.aar":
            with zipfile.ZipFile(os.path.join(DEPS, a)) as z:
                for n in z.namelist():
                    if n.endswith("classes.jar"):
                        interface_jar = os.path.join(DEPS, "interface-classes.jar")
                        with open(interface_jar, "wb") as f:
                            f.write(z.read(n))
                        break
    # 打成 jar 再 d8
    compiled = os.path.join(BUILD, "classes.jar")
    with zipfile.ZipFile(compiled, "w", zipfile.ZIP_DEFLATED) as z:
        for root, _, files in os.walk(out):
            for f in files:
                p = os.path.join(root, f)
                z.write(p, os.path.relpath(p, out))
    run(["java", "-cp", os.path.join(DEPS, "r8.jar"), "com.android.tools.r8.D8",
         "--min-api", "26", "--lib", ANDROID_FULL, "--classpath", api_jar,
         "--output", dex_out, compiled,
         service_jar if service_jar else "", interface_jar if interface_jar else ""])

    # 4) aapt2 链接（复用上游 manifest + resources）
    manifest = os.path.join(SRC, "AndroidManifest.xml")
    res = os.path.join(SRC, "res")
    assets = os.path.join(SRC, "assets")
    mres = os.path.join(BUILD, "res.zip")
    if os.path.isdir(res):
        run(["aapt2", "compile", "--dir", res, "-o", mres])
    cmd = ["aapt2", "link", "-I", ANDROID_FULL, "--manifest", manifest,
           "-o", os.path.join(BUILD, "base-unsigned.apk")]
    if os.path.isdir(res): cmd += ["-A", mres] if os.path.exists(mres) else ["-R", mres]
    if os.path.isdir(assets): cmd += ["-A", assets]
    run(cmd)
    # 把 dex 塞进去
    with zipfile.ZipFile(os.path.join(BUILD, "base-unsigned.apk"), "a", zipfile.ZIP_DEFLATED) as z:
        for d in os.listdir(dex_out):
            if d.endswith(".dex"):
                z.write(os.path.join(dex_out, d), d)
    # 5) 对齐 + 签名（生成临时 keystore）
    aligned = os.path.join(BUILD, "base-aligned.apk")
    run(["zipalign", "-f", "4", os.path.join(BUILD, "base-unsigned.apk"), aligned])
    ks = os.path.join(BUILD, "os3-test.p12")
    if not os.path.exists(ks):
        run(["keytool", "-genkeypair", "-keystore", ks, "-storetype", "PKCS12",
             "-storepass", "os3test", "-keypass", "os3test",
             "-alias", "os3", "-keyalg", "RSA", "-keysize", "2048",
             "-validity", "3650", "-dname", "CN=OS3 test build"])
    out_apk = os.path.join(BUILD, "bridge-os3.apk")
    run(["apksigner", "sign", "--ks", ks, "--ks-key-alias", "os3",
         "--ks-pass", "pass:os3test", "--key-pass", "pass:os3test",
         "--out", out_apk, aligned])
    print("DONE:", out_apk)

if __name__ == "__main__":
    main()
