// Streaming WSOLA-style time compressor for stereo int16 audio, used only while fast-forwarding.
//
// Every output segment is `hop + xfade` frames long: a short fade-in (xfade), a flat middle and a short
// fade-out (xfade). Neighbouring segments overlap by `xfade` frames and their fades sum to exactly 1.
// For each new segment the start point is nudged (+/- tol) to the place that best continues the previous
// segment's waveform, which hides the joins.
//
// Two flavours are created in emu_core.cpp:
//   smooth  : hop = xfade = 512  (classic WSOLA, music plays at N-times tempo, natural pitch)
//   natural : hop = 36000, xfade = 1440 (0.75 s clips played at their NORMAL speed and pitch)
//
// The maths of "natural": at N-times speed the game makes N seconds of sound per real second. Reading it at
// 1x (normal tempo) uses 1/N of it, so we play one clip of `hop` frames, then jump ahead by hop*N frames to
// where the game is by then, and play the next clip. Long clips matter: 100 ms clips are too short for the ear
// to recognise the music's tempo (it sounds like a fast blur), 0.75 s clips sound like the real thing.
//
// Neither class constant below is magic: tune NATURAL_HOP for longer/shorter clips.
//
// The output is a queue that is primed with a little silence when the speed changes. pull() then always
// returns exactly the number of frames asked for, so the caller can hand the audio device a perfectly
// regular amount of sound every tick. That keeps the emulator's frame pacing even.
#pragma once
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <vector>

constexpr int SMOOTH_HOP = 512, SMOOTH_XFADE = 512, SMOOTH_TOL = 256;
constexpr int NATURAL_HOP = 36000, NATURAL_XFADE = 1440, NATURAL_TOL = 480;

class TimeStretcher {
public:
    TimeStretcher(int hop, int xfade, int tol) : hop_(hop), xf_(xfade), tol_(tol), seg_(hop + xfade) {
        window_.resize((size_t) seg_);
        const double halfPi = 1.57079632679489661923;
        for (int i = 0; i < seg_; i++) {
            double w = 1.0;
            if (i < xf_) { double s = std::sin(halfPi * i / xf_); w = s * s; }
            else if (i >= seg_ - xf_) { double c = std::cos(halfPi * (i - (seg_ - xf_)) / xf_); w = c * c; }
            window_[(size_t) i] = (float) w;
        }
        reset();
    }

    void setRatio(double r) {
        if (r < 1.0) r = 1.0;
        if (std::fabs(r - ratio_) > 1e-6) { ratio_ = r; reset(); }
    }

    // Drops everything and queues silence so the first pulls never run dry.
    void reset() {
        in_.clear(); out_.clear();
        base_ = 0; nominal_ = 0.0; prevStart_ = -1; underruns_ = 0;
        acc_.assign((size_t) seg_ * 2, 0.f);
        size_t prime = (size_t) ((seg_ + tol_) / ratio_) + 1700;
        out_.assign(prime * 2, 0.f);
        outHead_ = 0;
    }

    // Append interleaved stereo int16 frames and synthesise whatever output is now possible.
    void push(const int16_t* stereo, int frames) {
        size_t old = in_.size();
        in_.resize(old + (size_t) frames * 2);
        for (int i = 0; i < frames * 2; i++) in_[old + (size_t) i] = stereo[i] * (1.0f / 32768.0f);
        process();
    }

    // Always writes exactly `want` frames (silence if the queue ran dry). Returns frames that were real.
    int pull(int16_t* out, int want) {
        int have = (int) ((out_.size() - outHead_) / 2);
        int n = std::min(want, have);
        for (int i = 0; i < n * 2; i++) {
            float v = out_[outHead_ + (size_t) i] * 32767.0f;
            out[i] = (int16_t) std::max(-32768.0f, std::min(32767.0f, v));
        }
        for (int i = n * 2; i < want * 2; i++) out[i] = 0;
        if (n < want) underruns_++;
        outHead_ += (size_t) n * 2;
        if (outHead_ > 65536 && outHead_ * 2 > out_.size()) {   // compact now and then, not every call
            out_.erase(out_.begin(), out_.begin() + (long) outHead_);
            outHead_ = 0;
        }
        return n;
    }

    int underruns() const { return underruns_; }
    int queued() const { return (int) ((out_.size() - outHead_) / 2); }

private:
    void process() {
        for (;;) {
            int64_t nom = (int64_t) std::llround(nominal_);
            int64_t lo = std::max<int64_t>(nom - tol_, base_);
            int64_t hi = nom + tol_;
            int64_t avail = base_ + (int64_t) (in_.size() / 2);
            if (avail < hi + seg_) return;  // wait for more input

            int64_t best = std::min(std::max(nom, lo), hi);
            if (prevStart_ >= 0) {
                // Pick the start that best continues the tail of the previous segment.
                int64_t ref = prevStart_ + hop_;
                double bestScore = -1e30;
                for (int64_t c = lo; c <= hi; c += 2) {
                    double dot = 0.0, en = 1e-9;
                    for (int i = 0; i < xf_; i += 4) {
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
            for (int i = 0; i < seg_; i++) {
                float w = window_[(size_t) i];
                acc_[(size_t) i * 2] += seg[i * 2] * w;
                acc_[(size_t) i * 2 + 1] += seg[i * 2 + 1] * w;
            }
            out_.insert(out_.end(), acc_.begin(), acc_.begin() + (long) hop_ * 2);
            std::copy(acc_.begin() + (long) hop_ * 2, acc_.end(), acc_.begin());
            std::fill(acc_.begin() + (long) xf_ * 2, acc_.end(), 0.f);

            prevStart_ = best;
            nominal_ += hop_ * ratio_;

            int64_t keep = std::min<int64_t>(prevStart_ + hop_, (int64_t) std::llround(nominal_) - tol_);
            if (keep > base_) {
                size_t drop = (size_t) (keep - base_);
                if (drop * 2 > in_.size()) drop = in_.size() / 2;
                in_.erase(in_.begin(), in_.begin() + (long) drop * 2);
                base_ += (int64_t) drop;
            }
        }
    }

    int hop_, xf_, tol_, seg_;
    double ratio_ = 1.0;
    std::vector<float> window_, in_, out_, acc_;
    size_t outHead_ = 0;
    int64_t base_ = 0, prevStart_ = -1;
    double nominal_ = 0.0;
    int underruns_ = 0;
};
