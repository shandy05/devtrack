
package com.devtrack.dto.admin;

import java.util.List;

public record AdminAuditLogPageResponse(
        List<AdminAuditLogResponse> entries,
        long totalEntries,
        int page,
        int size,
        boolean hasNext) {
}
