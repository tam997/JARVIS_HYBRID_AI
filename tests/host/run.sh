#!/usr/bin/env bash
# Run from repository root after :app:assembleDebug, with JDK 17 and CMake on PATH.
set -euo pipefail
src=offline-engine/src/main/cpp
out="${HOST_BUILD:-build/host}"
cache="${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2/files-2.1"
cp="$(find "$cache" -name kotlin-stdlib-2.1.20.jar -o -name kotlinx-coroutines-core-jvm-1.10.2.jar | paste -sd:)"
for module in core offline-engine; do
    cp="$cp:$module/build/intermediates/runtime_library_classes_jar/debug/bundleLibRuntimeToJarDebug/classes.jar"
done
cmake -G Ninja -S "$src/llama" -B "$out" -DBUILD_SHARED_LIBS=ON -DLLAMA_BUILD_COMMON=OFF -DLLAMA_BUILD_TESTS=OFF -DLLAMA_BUILD_EXAMPLES=OFF -DLLAMA_BUILD_TOOLS=OFF -DGGML_OPENMP=OFF -DGGML_LLAMAFILE=OFF -DGGML_NATIVE=OFF -DCMAKE_BUILD_TYPE=Release -DCMAKE_CXX_FLAGS_RELEASE="-O1 -DNDEBUG"
cmake --build "$out" -j2 --target llama
g++ -std=c++17 -fPIC -shared "$src/inference.cpp" -I"$src/llama/include" -I"$src/llama/ggml/include" \
    -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" -L"$out/bin" -lllama -o "$out/bin/libjarvis.so"
javac -cp "$cp" -d "$out" tests/host/Inference.java
LD_LIBRARY_PATH="$out/bin" java -cp "$cp:$out" -Djava.library.path="$out/bin" Inference "$1"
