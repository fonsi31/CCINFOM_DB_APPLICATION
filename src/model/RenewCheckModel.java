package model;

import java.math.BigDecimal;
import java.time.LocalDate;

import enums.*;

public class RenewCheckModel {

    // checkno identifies the check; appno ties it to one application (UNIQUE).
    // Both are protected during corrections, so neither can change.
    private final String checkno;
    private final String appno;
    private String awardref;
    private int units;              // SMALLINT UNSIGNED, always required (0 is a valid value)
    private BigDecimal gpa;         // DECIMAL(4,2), 1.00 - 5.00
    private LocalDate checkdt;
    private String checkby;
    private RenewalResult result;
    private String notes;           // required for Ineligible, otherwise optional (may be null)
    private int revno;

    // Constructor for a new renewal check (revno starts at 1, the DB default)
    public RenewCheckModel(
            String checkno,
            String appno,
            String awardref,
            int units,
            BigDecimal gpa,
            LocalDate checkdt,
            String checkby,
            RenewalResult result,
            String notes) {

        this(checkno, appno, awardref, units, gpa, checkdt, checkby, result, notes, 1);
    }

    // Constructor for retrieving an existing renewal check
    public RenewCheckModel(
            String checkno,
            String appno,
            String awardref,
            int units,
            BigDecimal gpa,
            LocalDate checkdt,
            String checkby,
            RenewalResult result,
            String notes,
            int revno) {

        this.checkno = checkno;
        this.appno = appno;
        this.awardref = awardref;
        this.units = units;
        this.gpa = gpa;
        this.checkdt = checkdt;
        this.checkby = checkby;
        this.result = result;
        this.notes = notes;
        this.revno = revno;
    }

    // Getters
    public String getCheckno() {
        return checkno;
    }

    public String getAppno() {
        return appno;
    }

    public String getAwardref() {
        return awardref;
    }

    public int getUnits() {
        return units;
    }

    public BigDecimal getGpa() {
        return gpa;
    }

    public LocalDate getCheckdt() {
        return checkdt;
    }

    public String getCheckby() {
        return checkby;
    }

    public RenewalResult getResult() {
        return result;
    }

    public String getNotes() {
        return notes;
    }

    public int getRevno() {
        return revno;
    }

    // Setters (no setters for checkno/appno: they identify the record)
    public void setAwardref(String awardref) {
        this.awardref = awardref;
    }

    public void setUnits(int units) {
        this.units = units;
    }

    public void setGpa(BigDecimal gpa) {
        this.gpa = gpa;
    }

    public void setCheckdt(LocalDate checkdt) {
        this.checkdt = checkdt;
    }

    public void setCheckby(String checkby) {
        this.checkby = checkby;
    }

    public void setResult(RenewalResult result) {
        this.result = result;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public void updateRevno() {
        this.revno++;
    }
}
