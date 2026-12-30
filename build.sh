#!/bin/bash
# Builds TapPocket.apk with the system JDK and the Android tools in ANDROID_TOOLS.
set -euo pipefail
cd "$(dirname "$0")"
TOOLS=${ANDROID_TOOLS:-$PWD/../clip-watch/tools}
ARM=$TOOLS/arm/usr/lib
BT=$ARM/android-sdk/build-tools/debian
JARS=$TOOLS/sdk/android-14/lib
SDK=tools/sdk37/android.jar
RES=$TOOLS/sdk/android-34/android.jar # the ARM aapt2 cannot read newer resource tables
native() { LD_LIBRARY_PATH=$ARM:$ARM/aarch64-linux-gnu:$ARM/aarch64-linux-gnu/android "$@"; }

rm -rf build; mkdir -p build/{gen,classes,dex,test}
javac -d build/test src/com/tappocket/{TapDetector,PatternMatcher}.java test/DetectorTest.java
java -cp build/test com.tappocket.DetectorTest

native "$BT/aapt2" compile --dir res -o build/res.zip
native "$BT/aapt2" link -I "$RES" --manifest AndroidManifest.xml --java build/gen -o build/base.apk \
    --min-sdk-version 31 --target-sdk-version 37 --version-code 4 --version-name 1.3 build/res.zip
javac -Xlint:all,-options,-deprecation -XDstringConcat=inline -source 17 -target 17 -classpath "$SDK" -d build/classes \
    src/com/tappocket/*.java build/gen/com/tappocket/R.java
java -cp tools/r8.jar com.android.tools.r8.D8 --release --min-api 31 --lib "$SDK" --output build/dex \
    $(find build/classes -name '*.class')
(cd build/dex && jar uf ../base.apk classes.dex)
native "$BT/zipalign" -f 4 build/base.apk build/aligned.apk
# Keep signing.jks and signing.pass (never publish them): updates need the same key.
if [ ! -f signing.jks ]; then
    (umask 077; head -c 24 /dev/urandom | base64 | tr -d '/+=\n' > signing.pass)
    keytool -genkeypair -keystore signing.jks -storepass:file signing.pass -alias tappocket \
        -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=TapPocket" 2>/dev/null
    chmod 600 signing.jks
fi
java -jar "$JARS/apksigner.jar" sign --ks signing.jks --ks-pass file:signing.pass --out TapPocket.apk build/aligned.apk
# Settings for the app tests in test/robo
cat > test/robo/src/test/resources/com/android/tools/test_config.properties <<T
android_merged_manifest=$PWD/AndroidManifest.xml
android_resource_apk=$PWD/build/base.apk
android_custom_package=com.tappocket
T
java -jar "$JARS/apksigner.jar" verify --verbose TapPocket.apk | head -5
ls -l TapPocket.apk
