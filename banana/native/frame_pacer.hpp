#pragma once
#include <chrono>

namespace tube {
// Pace FDO frame completion, rather than discard the last static update. The
// compositor receives its ordinary completion notification at the next slot.
class FramePacer {
public:
    using Clock = std::chrono::steady_clock;
    explicit FramePacer(std::chrono::milliseconds period = {}) : period_(period) {}
    bool complete(Clock::time_point now = Clock::now()) {
        if (period_.count() == 0) return true;
        if (armed_ && now < due_) return false;
        armed_ = true;
        due_ = now + period_;
        return true;
    }
private:
    std::chrono::milliseconds period_;
    Clock::time_point due_{};
    bool armed_ = false;
};
}
