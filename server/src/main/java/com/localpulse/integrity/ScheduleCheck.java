package com.localpulse.integrity;

import com.localpulse.common.ApiException;
import com.localpulse.network.NetworkService;
import com.localpulse.common.ReportType;

import org.springframework.stereotype.Component;

/** Compares a claim about trains with the timetable. */
@Component
public class ScheduleCheck {

    public enum Result {
        CONSISTENT, CONTRADICTED, NOT_APPLICABLE
    }

    /** A train is not missing until it is at least this late. */
    private static final int GRACE_MIN = 3;

    private final NetworkService network;

    public ScheduleCheck(NetworkService network) {
        this.network = network;
    }

    public Result check(ReportType type, String lineId, String stationId, String serviceId, int now) {
        if (!type.aboutTrains()) {
            return Result.NOT_APPLICABLE;
        }
        if (serviceId == null) {
            return consistentIf(network.anyTrainBetween(lineId, stationId, now - 60, now + 30));
        }
        int due = network.dueMinute(serviceId, stationId)
                .orElseThrow(() -> ApiException.badRequest("That train does not stop at this station."));
        int late = now - due;
        return consistentIf(switch (type) {
            case TRAIN_NOT_ARRIVED -> late >= GRACE_MIN && late <= 90;
            case CANCELLED -> late >= -120 && late <= 120;
            default -> late >= -60 && late <= 120;
        });
    }

    private static Result consistentIf(boolean consistent) {
        return consistent ? Result.CONSISTENT : Result.CONTRADICTED;
    }
}
