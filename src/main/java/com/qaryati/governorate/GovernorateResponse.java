package com.qaryati.governorate;

public record GovernorateResponse(Long id, String nameAr, String nameEn) {
    static GovernorateResponse from(Governorate governorate) {
        return new GovernorateResponse(governorate.getId(), governorate.getNameAr(), governorate.getNameEn());
    }
}
