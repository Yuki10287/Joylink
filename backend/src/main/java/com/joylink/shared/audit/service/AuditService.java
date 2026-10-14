package com.joylink.shared.audit.service;

import com.joylink.shared.audit.model.*;
import java.util.Map;

public interface AuditService {
    void record(LogType type, long actorId, LogAction action, LogTarget target,
            long targetId, LogResult result, Map<String, String> details);
}
