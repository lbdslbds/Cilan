"""Exercise the release APK as a user would, collecting per-process PSS and real screenshots."""
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PKG = "io.github.lbdslbds.cilan"
COMPONENT = PKG + "/.MainActivity"
BENCH = PKG + ".benchmark"
MEMORY_MIB = int(os.environ["MEMORY_BUDGET_MIB"])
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


def select(query, component=COMPONENT):
    shell("am", "start", "-W", "-a", "android.intent.action.PROCESS_TEXT", "-t", "text/plain",
          "--es", "android.intent.extra.PROCESS_TEXT", query, "-n", component)
    time.sleep(.9)


def memory(name, package=PKG):
    report = shell("dumpsys", "meminfo", package)
    (OUT / (name + ".txt")).write_text(report)
    val = int(re.search(r"TOTAL PSS:\s*(\d+)", report).group(1))
    samples.append((name, val))
    print(name, val, "KiB PSS", flush=True)


def benchmark():
    # External ADB observations of an R8-optimized offline build. No test runner in its process.
    adb("install", "-r", "Cilan-benchmark.apk", timeout=100)
    component = BENCH + "/" + PKG + ".MainActivity"
    shell("am", "start", "-W", "-S", "-n", component)
    find("查词输入框")
    memory("bench-start", BENCH)
    pid = shell("pidof", BENCH)
    for i, word in enumerate(("wave", "leaf", "book", "extended", "moon", "river", "water", "ocean"), 1):
        select(word, component)
        find("查询", True)
        find("英音")
        assert pid and shell("pidof", BENCH) == pid, "Benchmark process restarted"
        memory(f"bench-{i}-{word}", BENCH)
    time.sleep(7)
    memory("bench-settled", BENCH)
    budget_log = shell("logcat", "-d", "--pid=" + pid, "-s", "CilanBudget:I")
    (OUT / "budget.txt").write_text(budget_log)
    readings = re.findall(r"package=(-?\d+) process=(-?\d+)", budget_log)
    # Check the effective ceiling of the single process. Preserve both raw counters in budget.txt.
    limits = {min((int(n) for n in pair if int(n) > 0), default=-1) for pair in readings}
    if os.environ.get("CHECK_BUDGET", "").lower() == "true":
        assert limits == {MEMORY_MIB * 1024 * 1024}, f"Expected {MEMORY_MIB} MiB. Package/process readings: {readings}"
    (OUT / "frames.txt").write_text(shell("dumpsys", "gfxinfo", BENCH))
    shell("input", "keyevent", "3")
    time.sleep(4)
    memory("bench-background", BENCH)
    (OUT / "resume.txt").write_text(shell("am", "start", "-W", "-n", component))
    find("英音")
    assert shell("pidof", BENCH) == pid, "Process did not survive warm resume"
    memory("bench-resumed", BENCH)
    shell("am", "force-stop", BENCH)
    return limits


def flow_test():
    # A separate instrumentation APK injects synthetic JSON. This never touches the release package.
    for apk in ("Cilan-debug.apk", "Cilan-instrumentation.apk"):
        adb("install", "-r", apk, timeout=100)
    output = adb("shell", "am", "instrument", "-w",
                 PKG + ".debug.test/" + PKG + ".FlowTest", timeout=95)
    print(output)
    assert "COLLINS_FLOW_OK" in output, output
    for name in ("05-search", "06-article"):
        shot = adb("exec-out", "run-as", PKG + ".debug", "cat", "files/" + name + ".png", raw=True)
        assert shot.startswith(b"\x89PNG")
        (OUT / (name + ".png")).write_bytes(shot)
    return [int(re.search(name + r"_pss=(\d+)", output).group(1)) for name in ("search", "article")]


def pss_warning(readings, budget_mib):
    above = [f"{name} ({kib} KiB)" for name, kib in readings if kib > budget_mib * 1024]
    if above:
        return f"PSS above {budget_mib} MiB for " + ", ".join(above)
    return ""


def run():
    api = shell("getprop", "ro.build.version.sdk")
    print("System image", api, shell("getprop", "ro.product.cpu.abi"))
    assert api in ("36", "37") and api == os.environ.get("EXPECTED_API", api)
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
    shell("am", "force-stop", PKG)
    limits = benchmark()
    search, article = flow_test()
    summary = [f"## API {api} · x86_64 emulator", "", "Screen | PSS (KiB) | PSS (MiB)",
               "---|---:|---:"] + [f"{label} | {val} | {val/1024:.1f}" for label, val in samples]
    summary += ["", "01–04 use the release APK with a temporary signature.",
                "Bench rows use a separate optimized APK with offline synthetic responses.",
                "Eight lookups include one 48-sense article. Settled is after seven idle seconds, followed by background and warm resume."]
    warning = pss_warning(samples, MEMORY_MIB)
    summary += ["", warning or f"All release and benchmark PSS samples were within {MEMORY_MIB} MiB."]
    if limits:
        summary += ["", "### System-reported resident budget", "",
                    f"Effective budget for the single benchmark process: {min(limits) / 1048576:g} MiB. Budget accounting differs from PSS."]
    summary += ["", "### Instrumented debug app with synthetic responses", "",
                f"Search {search/1024:.1f} MiB PSS. Article {article/1024:.1f} MiB PSS.",
                "Includes debug and test overhead. No live network or audio. No peak memory measurement."]
    report = "\n".join(summary) + "\n"
    (OUT / "summary.md").write_text(report)
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as out:
            out.write(report)
    if warning:
        print("::warning::" + warning)


if __name__ == "__main__":
    try:
        run()
    except Exception:
        capture("failure")
        (OUT / "failure.log").write_text(shell("logcat", "-d", "-t", "600"))
        raise
