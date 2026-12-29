#pragma once

#include <algorithm>
#include <cstdint>

// A server wait can only move the next eligible time later. After it expires,
// space out the first ten actual sends (new chunks and retries).
struct DownloadFloodPacer {
    int64_t nextAt = 0;
    int remaining = 0;
    int gapMs = 100;

    void wait(int64_t now, int32_t seconds) {
        nextAt = std::max(nextAt, now + static_cast<int64_t>(seconds) * 1000);
        gapMs = 100;
        remaining = 10;
    }

    bool sent(int64_t now) {
        if (--remaining == 0) {
            return false;
        }
        nextAt = now + gapMs;
        gapMs = std::max(10, gapMs * 3 / 4);
        return true;
    }
};
