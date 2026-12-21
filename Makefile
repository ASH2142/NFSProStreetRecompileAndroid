UNITY_ANDROID ?= /Applications/Unity/Hub/Editor/6000.5.1f1/PlaybackEngines/AndroidPlayer
ANDROID_NDK_HOME ?= $(UNITY_ANDROID)/NDK
FLAGS := -std=c++17 -Wall -Wextra -Werror
.PHONY: test android check

test:
	mkdir -p build
	$(CXX) $(FLAGS) tests/profile.cpp -o build/profile-test
	./build/profile-test

check:
	$(CXX) $(FLAGS) $(CPPFLAGS) -fsyntax-only src/probe.cpp

android:
	@test -n "$(ANDROID_NDK_HOME)" || { echo "Set ANDROID_NDK_HOME"; exit 1; }
	mkdir -p build
	"$(ANDROID_NDK_HOME)/toolchains/llvm/prebuilt/darwin-x86_64/bin/aarch64-linux-android29-clang++" $(FLAGS) src/probe.cpp -Wl,-z,max-page-size=16384 -static-libstdc++ -lvulkan -o build/vk-probe
