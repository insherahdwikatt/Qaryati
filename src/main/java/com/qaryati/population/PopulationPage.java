package com.qaryati.population;

import java.util.List;

public record PopulationPage(List<PopulationView> content, int page, int size, long totalElements,
        int totalPages, boolean first, boolean last, String sort, String direction) {}
