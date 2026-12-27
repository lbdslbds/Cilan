"""Exercise the release APK as a user would, collecting per-process PSS and real screenshots."""
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PKG = "io.github.lbdslbds.cilan"
COMPONENT = PKG + "/.MainActivity"
OUT = Path("work/report")
OUT.mkdir(parents=True, exist_ok=True)
samples = []


def adb(*args, timeout=35, raw=False):
    result = subprocess.check_output(["adb", *args], timeout=timeout)
    return result if raw else result.decode(errors="replace").strip()


def shell(*args):
    return adb("shell", *args)


def capture(name):
    (OUT / (name + ".png")).write_bytes(adb("exec-out", "screencap", "-p", raw=True))


def tree():
    shell("uiautomator", "dump", "/sdcard/layout.xml")
    xml = adb("exec-out", "cat", "/sdcard/layout.xml")
    (OUT / "latest.xml").write_text(xml)
    return ET.fromstring(xml)


def find(label, click=False, tries=3):
    for _ in range(tries):
        time.sleep(.5)
        ui = tree()
        for node in ui.iter():
            if label in (node.get("text"), node.get("content-desc")):
                if click:
                    x0, y0, x1, y1 = map(int, re.findall(r"\d+", node.get("bounds")))
                    shell("input", "tap", str((x0+x1)//2), str((y0+y1)//2))
                return
    raise AssertionError("Missing " + label + ": " + str([v.get("text") or v.get("content-desc")
                        for v in ui.iter() if v.get("text") or v.get("content-desc")]))


def select(query):
    shell("am", "start", "-W", "-a", "android.intent.action.PROCESS_TEXT", "-t", "text/plain",
          "--es", "android.intent.extra.PROCESS_TEXT", query, "-n", COMPONENT)
    time.sleep(.9)


def memory(name):
    report = shell("dumpsys", "meminfo", PKG)
    (OUT / (name + ".txt")).write_text(report)
    val = int(re.search(r"TOTAL PSS:\s*(\d+)", report).group(1))
    samples.append((name, val))
    print(name, val, "KiB PSS", flush=True)


def flow_test():
    # A separate instrumentation APK injects synthetic JSON. This never touches the release package.
    for pattern in ("debug/*.apk", "androidTest/debug/*.apk"):
        apk, = Path("app/build/outputs/apk").glob(pattern)
        adb("install", "-r", str(apk), timeout=100)
    output = adb("shell", "am", "instrument", "-w",
                 PKG + ".debug.test/" + PKG + ".FlowTest", timeout=95)
    print(output)
    assert "COLLINS_FLOW_OK" in output, output
    for name in ("05-search", "06-article"):
        shot = adb("exec-out", "run-as", PKG + ".debug", "cat", "files/" + name + ".png", raw=True)
        assert shot.startswith(b"\x89PNG")
        (OUT / (name + ".png")).write_bytes(shot)
    return [int(re.search(name + r"_pss=(\d+)", output).group(1)) for name in ("search", "article")]


def run():
    api = shell("getprop", "ro.build.version.sdk")
    print("System image", api, shell("getprop", "ro.product.cpu.abi"))
    assert api == "36"
    adb("install", "-r", "Cilan-test.apk", timeout=100)
    shell("input", "keyevent", "82")
    shell("cmd", "uimode", "night", "no")
    shell("am", "start", "-W", "-S", "-n", COMPONENT)
    time.sleep(4)
    find("连接词典")
    memory("01-start")
    capture("01-start")
    ui = tree()
    assert any(node.get("password") == "true" for node in ui.iter())
    assert not any(x in ET.tostring(ui, encoding="unicode") for x in
                   ("每日一词", "生词本", "专题词库", "本地朗读", "翻译", "纠正为"))
    find("连接词典", True)
    find("请输入有效的 Collins API 密钥")
    shell("am", "start", "-W", "-a", "android.intent.action.SEND", "-t", "text/plain",
          "--es", "android.intent.extra.TEXT", "'This is a long sentence for validation.'", "-n", COMPONENT)
    find("请选择单词或短语")
    select("algorithm")
    find("待查询  ·  algorithm")
    capture("02-shared")
    memory("02-shared")
    shell("cmd", "uimode", "night", "yes")
    time.sleep(2)
    find("连接词典")
    capture("03-dark")
    memory("03-dark")
    shell("cmd", "window", "user-rotation", "lock", "1")
    time.sleep(3)
    find("待查询  ·  algorithm")
    capture("04-wide")
    memory("04-wide")
    shell("input", "keyevent", "3")
    time.sleep(2)
    services = shell("dumpsys", "activity", "services", PKG)
    assert "ServiceRecord{" not in services, services
    shell("cmd", "window", "user-rotation", "lock", "0")
    shell("cmd", "uimode", "night", "no")
    time.sleep(2)
    search, article = flow_test()
    summary = ["## Android 16 · x86_64 emulator", "", "Screen | PSS (KiB) | PSS (MiB)",
               "---|---:|---:"] + [f"{label} | {val} | {val/1024:.1f}" for label, val in samples]
    summary += ["", "Release setup screen only. Snapshots exclude the separate debug test and live API requests."]
    summary += ["", "### Instrumented debug app with synthetic responses", "",
                f"Search {search/1024:.1f} MiB PSS. Article {article/1024:.1f} MiB PSS.",
                "Includes debug and test overhead. No live network or audio. No peak memory measurement."]
    report = "\n".join(summary) + "\n"
    (OUT / "summary.md").write_text(report)
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as out:
            out.write(report)
    if max(value for _, value in samples) > 51200:
        print("::warning::PSS target of 50 MiB exceeded. Check the device report.")


try:
    run()
except Exception:
    capture("failure")
    (OUT / "failure.log").write_text(shell("logcat", "-d", "-t", "600"))
    raise
