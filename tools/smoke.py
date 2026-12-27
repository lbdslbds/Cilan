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


def share_sample():
    sample = "I love reading."
    shell("am", "start", "-W", "-a", "android.intent.action.SEND", "-t", "text/plain",
          "--es", "android.intent.extra.TEXT", "'I love reading.'", "-n", COMPONENT)
    find(sample)


def translate_sample():
    # Opt-in via the commit message. No real user data or credentials enter this test.
    share_sample()
    find("开始翻译", True)
    find("同意并翻译", True)
    try:
        find("译文", tries=6)
    except AssertionError:
        capture("translation-provider")
        ui = (OUT / "latest.xml").read_text()
        if not any(m in ui for m in ["连接超时", "未获得译文", "免费额度已用完"]):
            raise
        print("::warning::The public translation service was unavailable. See translation-provider.png")
        return
    memory("06a-translation")
    capture("06a-translation")
    find("交换翻译方向", True)
    find("开始翻译", True)
    find("译文", tries=6)
    capture("06b-reverse")


def local_services():
    # Run independently, even if the public service is offline or out of quota.
    share_sample()
    find("朗读原文", True)
    time.sleep(5)
    capture("06c-speech")
    memory("06c-speech")
    if "请检查语音包" in (ET.tostring(tree(), encoding="unicode")):
        print("The emulator reported a missing offline English voice.")
        find("关闭", True)
    find("本机翻译", True)
    find("开始翻译", True)
    time.sleep(13)
    capture("06d-offline")
    find("翻译原文")
    ui = (OUT / "latest.xml").read_text()
    assert "译文" in ui or "用其他应用翻译" in ui, "Neither translation nor fallback was offered"
    print("Offline service:", "manual alternative shown" if "用其他应用翻译" in ui else "returned a result")
    memory("06d-offline")


def run():
    api = shell("getprop", "ro.build.version.sdk")
    print("System image", api, shell("getprop", "ro.product.cpu.abi"))
    assert api == "36"
    adb("install", "-r", "Cilan-test.apk", timeout=100)
    shell("input", "keyevent", "82")
    shell("cmd", "uimode", "night", "no")
    shell("am", "start", "-W", "-S", "-n", COMPONENT)
    time.sleep(5)
    memory("01-home")
    capture("01-home")
    find("查词输入框", True)
    shell("input", "text", "protien")
    shell("input", "keyevent", "66")
    time.sleep(1)
    capture("02-spelling")
    find("纠正为 protein", True)
    find("protein")
    memory("03-protein")
    capture("03-protein")
    find("加入生词本", True)
    find("移出生词本")
    find("生词本", True)
    find("protein")
    capture("04-library")
    select("algorithm")
    find("algorithm")
    capture("05-shared")
    shell("input", "keyevent", "4")
    find("查词输入框")
    find("翻译", True)
    find("翻译原文")
    capture("06-translate")
    memory("06-translate")
    if os.environ.get("LIVE_TRANSLATION") == "true":
        translate_sample()
    local_services()
    for term in ["memory", "research", "hypothesis", "water", "dictionary", "apple", "neuron", "algorithm"]:
        select(term)
    time.sleep(3)
    memory("07-repeated")
    shell("cmd", "uimode", "night", "yes")
    time.sleep(2)
    find("algorithm")
    capture("08-night")
    shell("cmd", "window", "user-rotation", "lock", "1")
    time.sleep(3)
    capture("09-wide")
    find("algorithm")
    shell("input", "keyevent", "3")
    time.sleep(3)
    services = shell("dumpsys", "activity", "services", PKG)
    assert "ServiceRecord{" not in services, services
    print("No resident Android service")
    summary = ["## Android 16 · x86_64 emulator", "", "Screen | PSS (KiB) | PSS (MiB)",
               "---|---:|---:"] + [f"{label} | {val} | {val/1024:.1f}" for label, val in samples]
    summary += ["", "App process only. Snapshot measurements, not peak RAM or hardware results."]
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
