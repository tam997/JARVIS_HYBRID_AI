#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
bash painter/fetch.sh
export PATH="$ANDROID_HOME/cmake/3.22.1/bin:$PATH"
cmake -S painter -B build/art -G Ninja -DCMAKE_TOOLCHAIN_FILE="$ANDROID_HOME/ndk/27.3.13750724/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-31 -DANDROID_STL=c++_static -DCMAKE_BUILD_TYPE=Release -DCMAKE_CXX_FLAGS_RELEASE="-O2 -DNDEBUG"
cmake --build build/art --target jarvisart -j3
mkdir -p app/build/artLibs/arm64-v8a
cp build/art/libjarvisart.so app/build/artLibs/arm64-v8a/
