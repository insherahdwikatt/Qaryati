package com.qaryati.audit;

import java.util.List;
import java.util.Map;

/** Explicit business snapshots only, never authentication/request objects. */
public record AuditChange(String actorUsername, List<String> changedFields,
        Map<String, String> before, Map<String, String> after) {}
