// Audio self-test. Part 1 drives the real emulator core (emu_core.cpp) with a synthetic ROM that plays 440 Hz.
// Part 2 feeds the time stretcher a 20 Hz tremolo to prove "natural" keeps the original tempo.
#include "emu_core.h"
#include "time_stretch.h"
#include <algorithm>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <map>
#include <vector>

static double pitch(const std::vector<int16_t>& s, double* rms) {
    size_t N = s.size() / 2; if (N < 4000) { *rms = 0; return 0; }
    size_t a = N / 4, b = N * 3 / 4; int zc = 0; double e = 0;
    for (size_t i = a + 1; i < b; i++) { if ((s[2*(i-1)] < 0) != (s[2*i] < 0)) zc++; e += (double) s[2*i] * s[2*i]; }
    *rms = std::sqrt(e / (b - a));
    return zc / 2.0 / ((b - a) / (double) emu::OUT_RATE);
}
static int maxJump(const std::vector<int16_t>& s) {   // biggest sample-to-sample step on the left channel
    int m = 0; for (size_t i = 1; i < s.size() / 2; i++) m = std::max(m, std::abs(s[2*i] - s[2*(i-1)])); return m;
}

int main() {
    int ok = 1;
    if (!emu::load("tone.gba", "/tmp/audiotest/tone.sav", 1)) { puts("FAIL load"); return 1; }
    static int16_t out[65536];
    const char* names[] = {"natural", "muted", "smooth"};
    int baseJump = 0;   // a square wave has big jumps by nature; clicks must not exceed the 1x figure
    for (int mode : {emu::NATURAL, emu::SMOOTH}) {
        for (int speed : {1, 2, 4, 8, 16}) {
            std::vector<int16_t> all; std::map<int,int> sizes; long produced = 0; const int ticks = 300;
            for (int t = 0; t < ticks; t++) {
                int n = emu::step(speed, 0, out, 32768, mode, true);
                if (n < 0) { puts("FAIL step"); return 1; }
                if (t > 5) sizes[n]++;
                all.insert(all.end(), out, out + n * 2); produced += n;
            }
            double rms; double f = pitch(all, &rms);
            int jmp = maxJump(all); if (speed == 1 && mode == emu::NATURAL) baseJump = jmp;
            int lo = sizes.begin()->first, hi = sizes.rbegin()->first;
            bool steady = (hi - lo) <= 8 && lo >= 798 && hi <= 812;     // ~803 every tick, never bursty (was 512/1024)
            bool good = rms > 500 && std::fabs(f - 440) < 15 && steady && jmp <= baseJump * 1.1;
            printf("%-7s %2dx: %.0f frames/tick (min %d max %d), pitch %.0f Hz, rms %.0f, biggest sample jump %d  %s\n",
                   names[mode], speed, (double) produced / ticks, lo, hi, f, rms, jmp, good ? "OK" : "<-- PROBLEM");
            if (!good) ok = 0;
        }
    }
    // muted fast-forward: silent and steady
    { long nz = 0; int mn = 99999, mx = 0;
      for (int t = 0; t < 100; t++) { int n = emu::step(4, 0, out, 32768, emu::MUTE_FF, true); if (t > 3) { mn = std::min(mn, n); mx = std::max(mx, n); for (int i = 128*2; i < n*2; i++) nz += out[i] != 0; } }
      bool good = nz == 0 && mn == mx; printf("muted    4x: nonzero samples %ld, per tick %d..%d  %s\n", nz, mn, mx, good ? "OK" : "<-- PROBLEM"); if (!good) ok = 0; }
    // back to 1x after fast-forward: sound returns, no click
    { std::vector<int16_t> v; for (int t = 0; t < 60; t++) { int n = emu::step(t < 30 ? 4 : 1, 0, out, 32768, emu::NATURAL, true); v.insert(v.end(), out, out + n*2); }
      int j = maxJump(v); bool good = j <= baseJump * 1.1; printf("4x -> 1x switch: biggest jump %d  %s\n", j, good ? "OK" : "<-- PROBLEM"); if (!good) ok = 0; }

    static uint8_t frame[240*160*4]; emu::copyFrame(frame);
    printf("frame alpha byte = 0x%02X\n", frame[3]);
    emu::step(1, 0, out, 32768, emu::NATURAL, false); emu::step(1, 0, out, 32768, emu::NATURAL, false);
    printf("static picture reported as unchanged: %s\n", emu::frameChanged() ? "NO <-- PROBLEM" : "yes");
    if (emu::frameChanged()) ok = 0;
    int sv = emu::saveState("/tmp/audiotest/s.ss"); int ld = emu::loadState("/tmp/audiotest/s.ss"); int ch = emu::addCheat("t", "82003210 0001", true);
    printf("saveState: %d  loadState: %d  addCheat: %d  %s\n", sv, ld, ch, (sv && ld && ch) ? "OK" : "<-- PROBLEM");
    if (!(sv && ld && ch)) ok = 0;
    emu::clearCheats();
    emu::step(1, 0, out, 32768, emu::NATURAL, false);   // still fine after loadState
    emu::unload();

    // ---- Part 2: tempo. 440 Hz carrier, amplitude-modulated (natural: 4 Hz, smooth: 5 Hz) ----
    for (int mode = 0; mode < 2; mode++) {
        const int speed = 4; const double sr = 48000.0; const double modHz = mode == 0 ? 4.0 : 5.0;
        TimeStretcher ts = mode == 0 ? TimeStretcher(NATURAL_HOP, NATURAL_XFADE, NATURAL_TOL) : TimeStretcher(SMOOTH_HOP, SMOOTH_XFADE, SMOOTH_TOL);
        ts.setRatio(speed);
        std::vector<int16_t> in(803 * speed * 2), o(803 * 2), all; double ph = 0; long pos = 0;
        for (int t = 0; t < 400; t++) {
            for (int i = 0; i < 803 * speed; i++, pos++) {
                double env = 0.5 + 0.5 * std::sin(2 * M_PI * modHz * pos / sr);
                int16_t v = (int16_t) (12000 * env * std::sin(2 * M_PI * 440.0 * pos / sr)); in[2*i] = in[2*i+1] = v; (void) ph;
            }
            ts.push(in.data(), 803 * speed); ts.pull(o.data(), 803);
            if (t > 20) all.insert(all.end(), o.begin(), o.end());
        }
        // envelope: peak per 1 ms bucket, then count rises through the median
        size_t bk = 48; std::vector<double> e; for (size_t i = 0; i + bk <= all.size() / 2; i += bk) { double m = 0; for (size_t j = 0; j < bk; j++) m = std::max(m, std::fabs((double) all[2*(i+j)])); e.push_back(m); }
        std::vector<double> sorted = e; std::sort(sorted.begin(), sorted.end()); double thr = (sorted.front() + sorted.back()) / 2; int rises = 0;
        for (size_t i = 1; i < e.size(); i++) if (e[i-1] < thr && e[i] >= thr) rises++;
        double hz = rises / (e.size() * 0.001);
        // natural: ~20 Hz (original tempo, clips). smooth: ~80 Hz (4x tempo).
        bool good = mode == 0 ? (hz > 3.0 && hz < 5.5) : (hz > 16 && hz < 25);   // natural stays ~4 Hz (a 4x-sped sound would be 16 Hz); smooth: 5 x 4 = 20 Hz
        printf("tempo test %-7s 4x: modulation %.1f Hz (natural: original 4, 4x-sped would be 16 | smooth: original 5, 4x-sped = 20)  underruns %d  %s\n", names[mode == 0 ? 0 : 2], hz, ts.underruns(), good && ts.underruns() == 0 ? "OK" : "<-- PROBLEM");
        if (!good || ts.underruns()) ok = 0;
    }
    puts(ok ? "ALL AUDIO TESTS PASSED" : "AUDIO TESTS FAILED");
    return ok ? 0 : 1;
}
