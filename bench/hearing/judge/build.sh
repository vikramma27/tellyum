#!/usr/bin/env bash
# The app's own engine and rules, for the computer that judges. build.sh <ta|en>; leaves tools/
set -euo pipefail; mkdir -p tools; R=runtime/src/main/rust; commit=$(sed -n 's/^set(tiny_commit \(.*\))$/\1/p' runtime/src/main/cpp/CMakeLists.txt)
git clone -q --filter=blob:none --no-checkout https://github.com/dkaraush/tinyasr t; git -C t sparse-checkout set src; git -C t -c advice.detachedHead=false checkout -q "$commit"; git -C t apply "$PWD/$R/tinyasr.patch"; cp $R/food.rs $R/tellyum.rs t/src; cp $R/rust-toolchain.toml t
(cd t; cargo rustc --release --lib --crate-type staticlib -q); g++ -O2 -std=c++17 bench/hearing/judge/tiny.cpp t/target/release/libtinyasr.a -lpthread -ldl -lm -o tools/tiny
gradle -q -p bench/hearing/judge installDist; cp -r bench/hearing/judge/build/install/judge tools/judge
if [ "$1" = en ]; then
  curl -fsSL --retry 5 -o w.tgz https://github.com/ggml-org/whisper.cpp/archive/refs/tags/v1.9.6.tar.gz; echo "7ab15dc88022d2425ad94dcffd8abbf1b6d7018089b4e48d6b40780738e0b445  w.tgz" | sha256sum -c; mkdir w; tar xzf w.tgz -C w --strip-components 1
  cmake -S w -B w/build -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=OFF -DGGML_NATIVE=OFF -DGGML_OPENMP=OFF -DGGML_LLAMAFILE=OFF -DGGML_CPU_ARM_ARCH=armv8.2-a+dotprod+fp16 -DWHISPER_BUILD_TESTS=OFF -DWHISPER_BUILD_EXAMPLES=OFF > /dev/null; cmake --build w/build -j4 > build.log || { tail -30 build.log; exit 1; }
  g++ -O2 -std=c++17 -Iw/include -Iw/ggml/include bench/hearing/ear.cpp $(for l in whisper ggml ggml-cpu ggml-base; do find w/build -name lib$l.a; done) -lpthread -ldl -o tools/ear
fi
