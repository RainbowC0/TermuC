NAME := main
ARCH := arm64-v8a
VER  := 1.0
VERCODE := 1
MIN_SDK := 21
TAG_SDK := 34
JAR  := /system/framework/framework-res.apk
O    ?= build
CFLAGS := -Wall -O2 -fPIC
LFLAGS := -L/system/lib64 -llog -landroid -lEGL -lGLESv1_CM -shared -nostdlib++
# You have to prepare a keystore
SIG  := apksigner sign --ks ~/.android/debug.keystore --ks-pass pass:android --ks-type PKCS12 --out

TAG  := $(O)/jlib/lib/$(ARCH)/lib$(NAME).so
APK  := $(O)/app.apk
SAPK := $(O)/app-signed.apk

all: $(SAPK)

$(O)/%.o: %.cpp
	$(CXX) $(CFLAGS) -c $< -o $@

$(TAG): $(O)/main.o
	@mkdir -p `dirname $(TAG)`
	$(CXX) $(LFLAGS) $^ -o $@

$(SAPK): AndroidManifest.xml $(TAG)
	aapt p -f -I $(JAR) -F $(APK) -M $< --version-code $(VERCODE) --version-name $(VER) \
	--min-sdk-version $(MIN_SDK) --target-sdk-version $(TAG_SDK) $(O)/jlib && \
	$(SIG) $@ $(APK)

install: $(SAPK)
	xdg-open $<

.PHONY: clean
clean:
	rm -rf $(O)/*