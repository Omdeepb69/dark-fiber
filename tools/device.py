#!/usr/bin/env python3
"""Uses the installed app on an emulator or phone as a person would: reads the screen, taps, turns it, comes back.

    adb install app-release.apk && python3 tools/device.py out

Fails when something that should be on the screen is not, or when the app crashes. Erases the app's progress first.
"""
import os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

APP, OUT = "dev.darkfiber", sys.argv[1]
os.makedirs(OUT, exist_ok=True)
count = 0


def adb(*a, binary=False):
    r = subprocess.run(["adb", *a], stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=180)
    return r.stdout if binary else r.stdout.decode(errors="replace")


def sh(cmd): return adb("shell", cmd)


def nodes():
    for _ in range(8):
        sh("rm -f /sdcard/w.xml; uiautomator dump /sdcard/w.xml")
        x = adb("exec-out", "cat", "/sdcard/w.xml")
        if x.startswith("<?xml"):
            return [(e.get("text") or e.get("content-desc") or "", tuple(map(int, re.findall(r"-?\d+", e.get("bounds"))))) for e in ET.fromstring(x[:x.rindex(">") + 1]).iter("node")]
        time.sleep(1)
    raise SystemExit("the screen cannot be read")


def find(text, wait=20, need=True):
    end = time.time() + wait
    while True:
        n = nodes()
        hit = [b for t, b in n if t == text] or [b for t, b in n if text in t]
        hit = [b for b in hit if b[3] > b[1] and b[2] > b[0]]
        if hit: return hit[0]
        if time.time() > end:
            if not need: return None
            picture("missing"); crash()
            # A system dialog over the app is worth knowing about.
            raise SystemExit(f"not on the screen: {text!r}\nthere is: {[t for t, _ in n if t][:40]}")
        time.sleep(.7)


def tap(text, **k):
    a = find(text, **k); sh(f"input tap {(a[0] + a[2]) // 2} {(a[1] + a[3]) // 2}"); time.sleep(1)


def picture(name):
    global count; count += 1
    open(f"{OUT}/{count:02d}-{name}.png", "wb").write(adb("exec-out", "screencap", "-p", binary=True)); print(f"{count:02d} {name}", flush=True)


def crash():
    log = adb("logcat", "-d", "-b", "crash")
    if APP in log: open(f"{OUT}/crash.txt", "w").write(log); print(log[-6000:]); raise SystemExit("the app crashed")


def launch(): sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(3)


W, H = map(int, re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1])
adb("logcat", "-b", "crash", "-c"); sh(f"pm clear {APP}"); launch()
find("Build your first system", wait=60); picture("welcome")
tap("Build your first system"); find("You build a small list"); picture("project"); sh("input keyevent 4"); time.sleep(1)
find("The Covise handbook"); picture("handbook")

# Covise's own canvas, in the browser that Android brings along.
version = re.search(r"Current WebView package.*?, (\d+)", sh("dumpsys webviewupdate")); print("WebView", version and version[1])
if version and int(version[1]) < 111:
    tap("Canvas"); find("needs a newer browser part"); picture("canvas-too-old"); sh("input keyevent 4"); time.sleep(1)
else:
    # Android cannot read a screen that never stands still, so the running system is stopped before each look.
    def touch(b, wait=1.5): sh(f"input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}"); time.sleep(wait)
    def back(): sh("input keyevent 4"); time.sleep(1.5)
    tap("See what travels"); find("What travels"); tap("Watch it happen"); time.sleep(12); picture("canvas-opened")
    top = find("Design review", wait=60); run = (int(W * .85), top[1], W, top[3]); touch(run); find("Run"); back(); find("gateway"); find("events"); picture("canvas-stopped")
    send, broken = find("Send"), find("Break"); touch(run, 5); picture("canvas-runs"); touch(send); picture("canvas-send"); back(); touch(broken); picture("canvas-break"); back(); touch(run)
    sh("settings put system accelerometer_rotation 0; settings put system user_rotation 1"); time.sleep(4); picture("canvas-landscape"); find("gateway"); find("events")
    sh("settings put system user_rotation 0"); time.sleep(3); find("gateway"); sh("input keyevent 3"); time.sleep(2); launch(); find("gateway"); picture("canvas-came-back"); crash()
    for _ in range(4):
        if find("What travels", wait=1, need=False): break
        sh("input keyevent 4"); time.sleep(1.5)
    find("What travels"); sh("input keyevent 4"); time.sleep(1)
crash(); tap("Today"); tap("Start")
find("Everything waits for memory"); picture("lesson")
def answer(option, then):
    """What a reader does: follow the bar at the bottom, see the options, choose, commit, read why."""
    for _ in range(5):
        bar = find("A question is waiting", wait=1, need=False) or find("Choose your answer", wait=1, need=False)
        if not bar: break
        sh(f"input tap {W // 2} {(bar[1] + bar[3]) // 2}"); time.sleep(1.5)
    b = find(option)
    if b[3] > H * .93: raise SystemExit(f"{option!r} is off the screen")
    picture("options"); tap(option)
    for _ in range(3):
        c = find("Commit", wait=1, need=False)
        if c and c[3] < H * .95: break
        sh(f"input swipe {W // 2} {H * 3 // 4} {W // 2} {H // 2} 400"); time.sleep(1)
    tap("Commit"); find(then)


answer("Two to three years", "80 million nanoseconds"); answer("1380", "1,380 ms"); answer("Down the columns", "Each step lands")
picture("answered")

sh(f"am force-stop {APP}"); launch(); tap("Today"); find("Continue"); picture("progress-kept")
tap("Theory"); find("lessons lit"); picture("theory"); tap("Papers"); find("38 papers"); picture("papers"); sh("input keyevent 4"); time.sleep(1)
tap("Lab"); find("Open the canvas"); picture("lab"); tap("Interviews"); find("Make the call"); picture("defend"); sh("input keyevent 4"); time.sleep(1)
tap("Python pad"); find("Run"); tap("Run"); find("63% of requests"); picture("python")
sh("input keyevent 4"); time.sleep(1)
tap("The simple bench"); find("Requests per second"); tap("Run"); time.sleep(8); picture("bench")
sh("settings put system accelerometer_rotation 0; settings put system user_rotation 1"); time.sleep(3); picture("bench-landscape")
sh("settings put system user_rotation 0"); time.sleep(2); sh("input keyevent 4"); time.sleep(1); tap("Theory"); tap("Papers"); tap("Lamport clocks"); find("In 1978")
sh(f"input swipe {W // 2} {H * 3 // 4} {W // 2} {H // 4} 300"); time.sleep(2); picture("scrolled"); crash()

# A random swipe from the edge can leave the app, so it is brought back every 250 events.
inside = 0
for seed in range(16):
    m = sh(f"monkey -p {APP} -s {seed} --throttle 40 --pct-syskeys 0 --pct-appswitch 0 --pct-majornav 4 -v 250 2>&1")
    open(f"{OUT}/monkey.txt", "a").write(m); crash()
    if "Events injected: 250" not in m or "ANR in" in m or "CRASH" in m: print(m[-3000:]); raise SystemExit("random taps stopped the app")
    inside += APP in sh("dumpsys window | grep mCurrentFocus")
    if seed % 5 == 0: picture(f"random-{seed}")
    launch()
print(f"still in the app after {inside} of 16 rounds of random taps")
sh(f"am force-stop {APP}"); launch(); find("Handbook"); crash(); print("everything held")
