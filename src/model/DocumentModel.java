package model;

import java.time.LocalDate;

import enums.*;

public class DocumentModel {

    // (appno, doctype) together form the primary key, so neither can change
    private final String appno;
    private final DocType doctype;
    private LocalDate recvdate;
    private String docref;
    private DocumentResult result;
    private LocalDate verdate;
    private String verifyby;
    private String notes;
    private int revno;

    // Constructor for a new document receipt
    // result starts as Pending, verification fields blank, revno 1 (the DB defaults)
    public DocumentModel(
            String appno,
            DocType doctype,
            LocalDate recvdate,
            String docref) {

        this.appno = appno;
        this.doctype = doctype;
        this.recvdate = recvdate;
        this.docref = docref;
        this.result = DocumentResult.PENDING;
        this.verdate = null;
        this.verifyby = null;
        this.notes = null;
        this.revno = 1;
    }

    // Constructor for retrieving an existing document
    public DocumentModel(
            String appno,
            DocType doctype,
            LocalDate recvdate,
            String docref,
            DocumentResult result,
            LocalDate verdate,
            String verifyby,
            String notes,
            int revno) {

        this.appno = appno;
        this.doctype = doctype;
        this.recvdate = recvdate;
        this.docref = docref;
        this.result = result;
        this.verdate = verdate;
        this.verifyby = verifyby;
        this.notes = notes;
        this.revno = revno;
    }

    // Getters
    public String getAppno() {
        return appno;
    }

    public DocType getDoctype() {
        return doctype;
    }

    public LocalDate getRecvdate() {
        return recvdate;
    }

    public String getDocref() {
        return docref;
    }

    public DocumentResult getResult() {
        return result;
    }

    public LocalDate getVerdate() {
        return verdate;
    }

    public String getVerifyby() {
        return verifyby;
    }

    public String getNotes() {
        return notes;
    }

    public int getRevno() {
        return revno;
    }

    // Setters (no setters for appno/doctype: they identify the record)
    public void setRecvdate(LocalDate recvdate) {
        this.recvdate = recvdate;
    }

    public void setDocref(String docref) {
        this.docref = docref;
    }

    public void setResult(DocumentResult result) {
        this.result = result;
    }

    public void setVerdate(LocalDate verdate) {
        this.verdate = verdate;
    }

    public void setVerifyby(String verifyby) {
        this.verifyby = verifyby;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public void updateRevno() {
        this.revno++;
    }
}
