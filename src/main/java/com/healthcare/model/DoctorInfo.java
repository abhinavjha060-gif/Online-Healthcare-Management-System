package com.healthcare.model;

public class DoctorInfo {
    private final int doctorId;
    private final String name;
    private final String specialization;

    public DoctorInfo(int doctorId, String name, String specialization) {
        this.doctorId = doctorId;
        this.name = name;
        this.specialization = specialization;
    }

    public int getDoctorId()          { return doctorId; }
    public String getName()           { return name; }
    public String getSpecialization() { return specialization; }

    public String getLabel() {
        return name + " - " + specialization;
    }
}
