// Streaming WSOLA time-stretcher (pitch-preserving speed-up) for stereo int16 audio.
// ratio = 1.0 -> unused (caller passes audio straight through)
// ratio = 4.0 -> 4 seconds of input become 1 second of output, same pitch.
#pragma once
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <vector>

class TimeStretcher {
public:
    static constexpr int WIN = 1024;       // analysis/synthesis window (frames)
    static constexpr int HOP = WIN / 2;    // synthesis hop (50% overlap, Hann sums to 1)
    static constexpr int TOL = 256;        // +/- search range for best-matching segment

    TimeStretcher() {
        window_.resize(WIN);
        for (int i = 0; i < WIN; i++)
            window_[i] = 0.5f - 0.5f * (float) std::cos(2.0 * 3.14159265358979323846 * i / WIN);
        reset();
    }

    void setRatio(double r) {
        if (r < 1.0) r = 1.0;
        if (std::fabs(r - ratio_) > 1e-6) { ratio_ = r; reset(); }
    }

    void reset() {
        in_.clear(); out_.clear();
        base_ = 0; nominal_ = 0.0; prevStart_ = -1;
        ola_.assign((size_t) WIN * 2, 0.f);
    }

    // Append interleaved stereo int16 frames and synthesize whatever output is now possible.
    void push(const int16_t* stereo, int frames) {
        size_t old = in_.size();
        in_.resize(old + (size_t) frames * 2);
        for (int i = 0; i < frames * 2; i++) in_[old + i] = stereo[i] * (1.0f / 32768.0f);
        process();
    }

    // Take up to maxFrames of finished output. Returns frames written.
    int pull(int16_t* out, int maxFrames) {
        int n = std::min<int>(maxFrames, (int) (out_.size() / 2));
        for (int i = 0; i < n * 2; i++) {
            float v = out_[i] * 32767.0f;
            out[i] = (int16_t) std::max(-32768.0f, std::min(32767.0f, v));
        }
        out_.erase(out_.begin(), out_.begin() + (size_t) n * 2);
        return n;
    }

private:
    void process() {
        for (;;) {
            int64_t nom = (int64_t) std::llround(nominal_);
            int64_t lo = std::max<int64_t>(nom - TOL, base_);
            int64_t hi = nom + TOL;
            int64_t avail = base_ + (int64_t) (in_.size() / 2);
            if (avail < hi + WIN) return;  // wait for more input

            int64_t best = std::min(std::max(nom, lo), hi);
            if (prevStart_ >= 0) {
                // Pick the segment that best continues the previous one (waveform similarity).
                int64_t ref = prevStart_ + HOP;
                double bestScore = -1e30;
                for (int64_t c = lo; c <= hi; c += 2) {
                    double dot = 0.0, en = 1e-9;
                    for (int i = 0; i < HOP; i += 4) {
                        const float* a = &in_[(size_t) (ref - base_ + i) * 2];
                        const float* b = &in_[(size_t) (c - base_ + i) * 2];
                        float ma = a[0] + a[1], mb = b[0] + b[1];
                        dot += (double) ma * mb;
                        en += (double) mb * mb;
                    }
                    double score = dot / std::sqrt(en);
                    if (score > bestScore) { bestScore = score; best = c; }
                }
            }

            const float* seg = &in_[(size_t) (best - base_) * 2];
            for (int i = 0; i < WIN; i++) {
                float w = window_[i];
                ola_[(size_t) i * 2] += seg[i * 2] * w;
                ola_[(size_t) i * 2 + 1] += seg[i * 2 + 1] * w;
            }
            out_.insert(out_.end(), ola_.begin(), ola_.begin() + (long) HOP * 2);
            std::copy(ola_.begin() + (long) HOP * 2, ola_.end(), ola_.begin());
            std::fill(ola_.begin() + (long) HOP * 2, ola_.end(), 0.f);

            prevStart_ = best;
            nominal_ += HOP * ratio_;

            int64_t keep = std::min<int64_t>(prevStart_, (int64_t) std::llround(nominal_) - TOL);
            if (keep > base_) {
                size_t drop = (size_t) (keep - base_);
                if (drop * 2 > in_.size()) drop = in_.size() / 2;
                in_.erase(in_.begin(), in_.begin() + (long) drop * 2);
                base_ += (int64_t) drop;
            }
        }
    }

    double ratio_ = 1.0;
    std::vector<float> window_, in_, out_, ola_;
    int64_t base_ = 0, prevStart_ = -1;
    double nominal_ = 0.0;
};
