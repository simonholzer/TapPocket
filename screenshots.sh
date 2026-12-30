#!/bin/bash
# Draws docs/*.png with an emulated x86-64 Java (about 5 minutes on the Pi). Run build.sh and the app tests first.
set -euo pipefail
cd "$(dirname "$0")/test/robo"
X=$(realpath ../../tools/x86)
for t in light dark; do
    "$X/usr/bin/qemu-x86_64-static" -L "$X/root" -E LD_LIBRARY_PATH="$X/root/usr/lib/x86_64-linux-gnu" "$X/jdk/bin/java" \
        -Xmx2g -XX:TieredStopAtLevel=1 -XX:+UseSerialGC -Dshot=$t -cp "target/test-classes:target/classes:$(cat target/cp.txt)" \
        org.junit.runner.JUnitCore com.tappocket.Screenshots > target/shot-$t.log 2>&1 &
done
wait
grep -hE '^OK|^Tests run|Error|Exception' target/shot-*.log | head
