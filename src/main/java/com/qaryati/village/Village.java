package com.qaryati.village;

import com.qaryati.governorate.Governorate;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "villages")
public class Village {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "governorate_id")
    private Governorate governorate;

    @Column(name = "name_ar", nullable = false)
    private String nameAr;

    @Column(name = "name_en")
    private String nameEn;

    @Column(name = "name_origin", columnDefinition = "text")
    private String nameOrigin;

    @Column(name = "local_affiliation")
    private String localAffiliation;

    @Column(name = "location_description", columnDefinition = "text")
    private String locationDescription;

    @Column(name = "latitude")
    private BigDecimal latitude;

    @Column(name = "longitude")
    private BigDecimal longitude;

    @Column(name = "elevation_m")
    private BigDecimal elevationM;

    @Column(name = "land_area_km2")
    private BigDecimal landAreaKm2;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false)
    private OffsetDateTime updatedAt;

    protected Village() {
    }

    public Village(String nameAr) {
        this.nameAr = nameAr;
    }

    public Long getId() { return id; }
    public Governorate getGovernorate() { return governorate; }
    public void setGovernorate(Governorate governorate) { this.governorate = governorate; }
    public String getNameAr() { return nameAr; }
    public void setNameAr(String nameAr) { this.nameAr = nameAr; }
    public String getNameEn() { return nameEn; }
    public void setNameEn(String nameEn) { this.nameEn = nameEn; }
    public String getNameOrigin() { return nameOrigin; }
    public void setNameOrigin(String nameOrigin) { this.nameOrigin = nameOrigin; }
    public String getLocalAffiliation() { return localAffiliation; }
    public void setLocalAffiliation(String localAffiliation) { this.localAffiliation = localAffiliation; }
    public String getLocationDescription() { return locationDescription; }
    public void setLocationDescription(String locationDescription) { this.locationDescription = locationDescription; }
    public BigDecimal getLatitude() { return latitude; }
    public void setLatitude(BigDecimal latitude) { this.latitude = latitude; }
    public BigDecimal getLongitude() { return longitude; }
    public void setLongitude(BigDecimal longitude) { this.longitude = longitude; }
    public BigDecimal getElevationM() { return elevationM; }
    public void setElevationM(BigDecimal elevationM) { this.elevationM = elevationM; }
    public BigDecimal getLandAreaKm2() { return landAreaKm2; }
    public void setLandAreaKm2(BigDecimal landAreaKm2) { this.landAreaKm2 = landAreaKm2; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    void markUpdated() { updatedAt = OffsetDateTime.now(java.time.ZoneOffset.UTC); }
}
