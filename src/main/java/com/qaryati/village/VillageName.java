package com.qaryati.village;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Id;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.FetchType;
import jakarta.persistence.Column;

@Entity
@Table(name = "village_names")
public class VillageName {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "village_id", nullable = false)
    private Village village;
    @Column(name = "name", nullable = false)
    private String name;
    @Column(name = "language_code")
    private String languageCode;
    @Column(name = "name_type")
    private String nameType;
    @Column(name = "notes", columnDefinition = "text")
    private String notes;

    protected VillageName() {
    }

    public VillageName(Village village, String name) {
        this.village = village;
        this.name = name;
    }

    public Long getId() {
        return id;
    }

    public Village getVillage() {
        return village;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getLanguageCode() {
        return languageCode;
    }

    public void setLanguageCode(String languageCode) {
        this.languageCode = languageCode;
    }

    public String getNameType() {
        return nameType;
    }

    public void setNameType(String nameType) {
        this.nameType = nameType;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}