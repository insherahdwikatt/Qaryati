package com.qaryati.village;

import com.qaryati.source.SourceResponse;

public record VillageSourceResponse(Long id, Long villageId, Long sourceId, String citationDetails, SourceResponse source) {}
