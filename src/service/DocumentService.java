package service;

import model.*;
import enums.*;
import dao.*;
import java.util.ArrayList;
import java.time.LocalDate;
import java.sql.*;

public class DocumentService {
	
	private ApplicationService applicationService;
	private OfferingService offeringService;
	private ProgramService programService;
	private DocumentDAO documentDao;
	
	public DocumentService(ApplicationService applicationService, OfferingService offeringService,
			ProgramService programService, DocumentDAO documentDao) {
		this.applicationService = applicationService;
		this.offeringService = offeringService;
		this.programService = programService;
		this.documentDao = documentDao;
	}
	
	public void createDocument(String appno, DocType doctype,
			LocalDate recvdate, String docref) throws SQLException{
		ApplicationModel application = this.applicationService.findByAppno(appno);
		if(application == null) {
			throw new IllegalArgumentException("application not found!");
		}
		
		if(application.getStatus() != ApplicationStatus.SUBMITTED) {
			throw new IllegalArgumentException("this application has already been evaluated or is final");
		}
		
		OfferingModel offering = this.offeringService.getOfferingByOfferno(application.getOfferno());
		if(offering == null) {
			throw new IllegalArgumentException("offering not found!");
		}
		ProgramModel program = this.programService.getProgByProgCode(offering.getProgcode());
		if(program == null) {
			throw new IllegalArgumentException("program not found!");
		}
		
		ArrayList<DocType> doctypes = this.documentDao.getRequiredDocTypes(program.getProgtype());
		
		if(!doctypes.contains(doctype)) {
			throw new IllegalArgumentException("Document is not eligible for this program type!");
		}
		
		if(recvdate != null) {
			if(recvdate.isBefore(application.getSubmitdt())) {
				throw new IllegalArgumentException("document submission can't precede application submission");
			}
			if(recvdate.isAfter(LocalDate.now())) {
				throw new IllegalArgumentException("document submission can't be in the future");
			}
		}
		else {
			recvdate = LocalDate.now();
		}
		
		if(docref == null || docref.trim().equals("")) {
			throw new IllegalArgumentException("docref can't be empty");
		}
		
		docref = docref.trim();
		
		if(docref.length() > 40) {
			throw new IllegalArgumentException("docref can't be more than 40 characters");
		}
		
		DocumentModel newDoc = new DocumentModel(appno, doctype, recvdate, docref);
		boolean success;
		
		try {
			success = this.documentDao.insertDocument(newDoc);
			if(!success) {
				throw new IllegalStateException(
						"Application was changed by another user (No longer Submitted). Please reload");
			}
		}
		catch(SQLIntegrityConstraintViolationException e) {
			throw new IllegalArgumentException("This applicant has already submitted this document!");
		}
	}

	public void verifyDocument(DocumentModel document,
			DocumentResult result, String verifyby, String notes) throws SQLException{
		if (result != DocumentResult.ACCEPTED && result != DocumentResult.REJECTED) {
			throw new IllegalArgumentException("Verification result should be accepted or rejected");
		}
		
		ApplicationModel application = this.applicationService.findByAppno(document.getAppno());
		if(application == null) {
			throw new IllegalArgumentException("No application found!");
		}
		
		if (application.getStatus() != ApplicationStatus.SUBMITTED) {
			throw new IllegalArgumentException("this application has already been evaluated or is final");
		}
		
		LocalDate verdate = LocalDate.now();
		
		if(verdate.isBefore(document.getRecvdate())) {
			throw new IllegalArgumentException("verdate can't precede recvdate");
		}
		
		if(verifyby == null) {
			throw new IllegalArgumentException("verifyby is required");
		}
		verifyby = verifyby.trim();
		
		if(verifyby.equals("")) {
			throw new IllegalArgumentException("verifyby can't be empty");
		}
		
		if(verifyby.length() > 100) {
			throw new IllegalArgumentException("verifyby can't be more than 100 characters");
		}
		
		if(result == DocumentResult.REJECTED) {
			if(notes == null) {
				throw new IllegalArgumentException("Notes are required for rejected documents");
			}
			notes = notes.trim();
			if(notes.equals("")) {
				throw new IllegalArgumentException("Notes can't be empty for rejected documents");
			}
		}
		
		if (notes != null) {
			notes = notes.trim();
			if(notes.length() > 255) {
				throw new IllegalArgumentException("Notes can't be more than 255 characters");
			}
			else if (notes.equals("")) {
				notes = null;
			}
		}
		
		boolean success = this.documentDao.updateVerification(result, verdate, verifyby, 
				notes, document.getAppno(), document.getDoctype(), document.getRevno());
		
		if(!success) {
			throw new IllegalArgumentException(
					"The document or the application have been edited. Please reload.");
		}
	}
}
