package com.joylink.shared.audit.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.joylink.shared.audit.mapper.OperationLogMapper;
import com.joylink.shared.audit.model.*;
import com.joylink.shared.audit.service.AuditService;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class AuditServiceImpl implements AuditService {
    private final OperationLogMapper mapper;
    private final ObjectMapper json;
    public AuditServiceImpl(OperationLogMapper mapper, ObjectMapper json) { this.mapper = mapper; this.json = json; }
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(LogType type, long actorId, LogAction action, LogTarget target,
            long targetId, LogResult result, Map<String, String> details) {
        var log = new OperationLog();
        log.setLogType(type); log.setActorUserId(actorId); log.setAction(action);
        log.setTargetType(target); log.setTargetId(targetId); log.setResult(result);
        try { log.setDetailJson(json.writeValueAsString(details)); }
        catch (JsonProcessingException failure) { throw new IllegalArgumentException("Invalid audit details", failure); }
        if (mapper.insert(log) != 1) throw new IllegalStateException("Audit write count mismatch");
    }
}
