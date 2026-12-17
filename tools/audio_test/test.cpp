#include "emu_core.h"
#include <cmath>
#include <cstdio>
#include <vector>
#include <cstdlib>
static double analyse(const std::vector<int16_t>& s, double* rms) {
    size_t N = s.size() / 2; if (N < 4000) { *rms = 0; return 0; }
    size_t a = N / 4, b = N * 3 / 4; int zc = 0; double e = 0;
    for (size_t i = a + 1; i < b; i++) { if ((s[2*(i-1)] < 0) != (s[2*i] < 0)) zc++; e += (double) s[2*i] * s[2*i]; }
    *rms = std::sqrt(e / (b - a));
    return zc / 2.0 / ((b - a) / (double) emu::OUT_RATE);
}
int main(int argc, char** argv) {
    int ok = 1;
    if (!emu::load("tone.gba", "/tmp/audiotest/tone.sav", 1)) { puts("FAIL load"); return 1; }
    printf("loaded: title='%s'\n", emu::gameTitle().c_str());
    static int16_t out[65536];
    for (int speed : {1, 2, 4, 8, 16}) {
        std::vector<int16_t> all; int ticks = 0;
        long produced = 0;
        for (int t = 0; t < 240 / (speed > 1 ? 1 : 1); t++) {
            int n = emu::step(speed, 0, out, 32768, emu::STRETCH, true);
            if (n < 0) { puts("FAIL step"); return 1; }
            all.insert(all.end(), out, out + n * 2); produced += n; ticks++;
        }
        double rms; double f = analyse(all, &rms);
        double secs = ticks / 59.7275;
        printf("speed %2dx: %5ld audio frames over %d ticks (%.0f per tick), pitch %.0f Hz, rms %.0f %s\n",
               speed, produced, ticks, (double) produced / ticks, f, rms,
               (rms > 500 && std::fabs(f - 440) < 15) ? "OK" : "<-- PROBLEM");
        if (!(rms > 500 && std::fabs(f - 440) < 15)) ok = 0;
        (void) secs;
    }
    // video frame sanity + state + cheats
    static uint8_t frame[240*160*4]; emu::copyFrame(frame);
    printf("frame alpha byte = 0x%02X\n", frame[3]);
    printf("saveState: %d\n", emu::saveState("/tmp/audiotest/s.ss"));
    printf("loadState: %d\n", emu::loadState("/tmp/audiotest/s.ss"));
    printf("addCheat GS: %d\n", emu::addCheat("t", "82003210 0001", true));
    emu::clearCheats();
    // muted-in-FF mode + volume
    emu::setVolume(50);
    int n = emu::step(1, 0, out, 32768, emu::STRETCH, false); std::vector<int16_t> v(out, out + n*2);
    for (int i=0;i<30;i++){ n = emu::step(1,0,out,32768,emu::STRETCH,false); v.insert(v.end(), out, out+n*2);} 
    double rms; analyse(v, &rms); printf("volume 50%% rms ~ %.0f\n", rms);
    emu::unload();
    puts(ok ? "ALL AUDIO TESTS PASSED" : "AUDIO TESTS FAILED");
    return ok ? 0 : 1;
}
