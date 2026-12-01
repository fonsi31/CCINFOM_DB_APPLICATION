package service;

import dao.*;

import enums.*;
import model.*;
import java.sql.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;

public class OfferingService {
	
	private OfferingDAO offeringDAO;
	private ProgramService programService;
	
	
	public OfferingService(OfferingDAO offeringDAO, ProgramService programService) {
		this.offeringDAO = offeringDAO;
		this.programService = programService;
	}
	
	public OfferingModel getOfferingByOfferno(String offerno) throws SQLException {
		if(offerno == null || offerno.trim().isEmpty()) {
			return null;
		}
		
		return this.offeringDAO.retrieveOffering(offerno.trim());
	}
	
	public ArrayList<OfferingModel> getAllOfferings() throws SQLException {
		return this.offeringDAO.retrieveAllOfferings();
	}
	
	public ArrayList<OfferingModel> getOfferingsByProg(String progcode) throws SQLException {
		return this.getOfferingsBy(2, progcode, null, null);
	}
	
	//offerings that can accept a new application today:
	//status is Open and today is within the application window
	public ArrayList<OfferingModel> getOpenOfferings() throws SQLException {
		String today = LocalDate.now().toString();
		
		String query = OfferingDAO.BASE_SELECT + """
				WHERE o.status = 'Open'
				AND ? BETWEEN o.opendt AND o.closedt
				ORDER BY o.closedt, o.offerno
				""";
		
		return this.offeringDAO.getOfferingsBy(query, today);
	}
	
	//search fields required by the spec: reference, program, state,
	//application dates and coverage dates
	public ArrayList<OfferingModel> getOfferingsBy(
			int mode, String identifier, String from, String to) throws SQLException {
		
		String query;
		
		//modes 4 and 5 search by date range and don't use identifier
		if(mode != 4 && mode != 5) {
			if(identifier == null || identifier.trim().isEmpty()) {
				throw new IllegalArgumentException("Search value cannot be empty");
			}
			identifier = identifier.trim();
		}
		
		switch(mode) {
		
		case 1: //by offerno
			query = OfferingDAO.BASE_SELECT + """
					WHERE o.offerno = ?
					ORDER BY o.offerno
					""";
			break;
			
		case 2: //by progcode
			query = OfferingDAO.BASE_SELECT + """
					WHERE o.progcode = ?
					ORDER BY o.opendt, o.offerno
					""";
			break;
			
		case 3: //by status (Planned, Open, Closed, Cancelled)
			OfferingStatus status = OfferingStatus.fromDatabaseValue(identifier);
			identifier = status.toDatabaseValue();
			
			query = OfferingDAO.BASE_SELECT + """
					WHERE o.status = ?
					ORDER BY o.offerno
					""";
			break;
			
		case 4: //application window overlaps the date range
			String[] appRange = this.validateDateRange(from, to);
			
			//window starts on/before the range ends AND ends on/after the range starts
			query = OfferingDAO.BASE_SELECT + """
					WHERE o.opendt <= ? AND o.closedt >= ?
					ORDER BY o.opendt, o.offerno
					""";
			return this.offeringDAO.getOfferingsBy(query, appRange[1], appRange[0]);
			
		case 5: //coverage period overlaps the date range
			String[] coverRange = this.validateDateRange(from, to);
			
			query = OfferingDAO.BASE_SELECT + """
					WHERE o.coverst <= ? AND o.coverend >= ?
					ORDER BY o.coverst, o.offerno
					""";
			return this.offeringDAO.getOfferingsBy(query, coverRange[1], coverRange[0]);
			
		default:
			throw new IllegalArgumentException("Invalid Search mode!");
		}
		
		return this.offeringDAO.getOfferingsBy(query, identifier);
	}
	
	//checks both dates and their order; returns {start, end} as yyyy-MM-dd strings
	private String[] validateDateRange(String from, String to) {
		LocalDate start = this.parseDate(from);
		LocalDate end = this.parseDate(to);
		
		if(end.isBefore(start)) {
			throw new IllegalArgumentException("End date cannot be before start date");
		}
		
		return new String[] {start.toString(), end.toString()};
	}
	
	//parses a yyyy-MM-dd date, with a clear message on bad input
	private LocalDate parseDate(String value) {
		try {
			return LocalDate.parse(value.trim());
		}
		catch(NullPointerException | DateTimeParseException e) {
			throw new IllegalArgumentException("Dates must use the format YYYY-MM-DD");
		}
	}
	
	//---------------------------------------------------------------------------------
	// Create
	//---------------------------------------------------------------------------------
	
	/*
	 * Creates a Planned offering under an active program.
	 * Planned dates may be in the future. Returns the issued offering number.
	 */
	public String createOffering(String progcode, String title,
	        LocalDate opendt, LocalDate closedt,
	        LocalDate coverst, LocalDate coverend,
	        int slots, String remarks) throws SQLException{
		
		//program: exists and is active (reloaded here rather than trusting the menu's copy)
		if(progcode == null || progcode.trim().isEmpty()) {
			throw new IllegalArgumentException("Program code is required");
		}
		progcode = progcode.trim();
		
		ProgramModel program = this.programService.getProgByProgCode(progcode);
		if(program == null) {
			throw new IllegalArgumentException("Program doesn't exist");
		}
		if(program.isActive() != 1) {
			throw new IllegalArgumentException(
					"Cannot create an offering: program " + progcode + " is inactive");
		}
		
		//title: required, <= 120
		title = this.requiredText(title, "Title", 120);
		
		//application window and coverage period: required and ordered
		if(opendt == null || closedt == null) {
			throw new IllegalArgumentException("Opening and closing dates are required");
		}
		if(closedt.isBefore(opendt)) {
			throw new IllegalArgumentException("Closing date can't be before the opening date");
		}
		if(coverst == null || coverend == null) {
			throw new IllegalArgumentException("Coverage start and end dates are required");
		}
		if(coverend.isBefore(coverst)) {
			throw new IllegalArgumentException("Coverage end can't be before coverage start");
		}
		
		//slots: positive, fits SMALLINT UNSIGNED
		if(slots <= 0) {
			throw new IllegalArgumentException("Slots must be greater than 0");
		}
		if(slots > 65535) {
			throw new IllegalArgumentException("Slots value is too large");
		}
		
		//remarks: optional, blank -> null, <= 255
		remarks = this.optionalText(remarks, "Remarks", 255);
		
		//insert; retry if another save took the same generated offerno at the same moment
		for(int attempt = 1; attempt <= 10; attempt++) {
			String offerno = this.generateOfferno();
			OfferingModel offering = new OfferingModel(offerno, progcode, title, opendt, closedt,
					coverst, coverend, slots, OfferingStatus.PLANNED, remarks, 1);
			
			boolean success;
			try {
				success = this.offeringDAO.insertOffering(offering);
			}
			catch(SQLIntegrityConstraintViolationException e) {
				//offerno collided with another save: wait briefly, then retry with a fresh number
				try {
					Thread.sleep(10 + (long)(Math.random() * 40));
				}
				catch(InterruptedException ie) {
					Thread.currentThread().interrupt();
				}
				continue;
			}
			
			if(!success) {
				throw new IllegalStateException(
						"Program " + progcode + " was deactivated or deleted by another user. Please reload");
			}
			return offerno;
		}
		
		throw new IllegalStateException("Could not issue an offering number. Please try again");
	}
	
	//OF + current year + 3-digit sequence, e.g. OF2026001 (same scheme as the seed data)
	private String generateOfferno() throws SQLException{
		int year = LocalDate.now().getYear();
		String latest = this.offeringDAO.getLatestOfferno(year);
		
		if(latest == null) {
			return "OF" + year + "001";
		}
		
		int seq = Integer.parseInt(latest.substring(6)) + 1;
		if(seq > 999) {
			throw new IllegalStateException("Offering numbers for " + year + " are used up");
		}
		return "OF" + year + String.format("%03d", seq);
	}
	
	//---------------------------------------------------------------------------------
	// Status changes: Planned -> Open -> Closed, and cancel from Planned/Open/Closed.
	// Each passes the offering the user loaded; its revno guards against stale changes,
	// and the allowed starting status is checked again in the UPDATE itself.
	//---------------------------------------------------------------------------------
	
	//Planned -> Open: today must be inside the application window and the program active
	public void openOffering(OfferingModel offering) throws SQLException{
		this.requireOffering(offering);
		
		if(offering.getStatus() != OfferingStatus.PLANNED) {
			throw new IllegalArgumentException(
					"Only Planned offerings can be opened (current status: "
					+ offering.getStatus().toDatabaseValue() + ")");
		}
		
		LocalDate today = LocalDate.now();
		if(today.isBefore(offering.getOpendt()) || today.isAfter(offering.getClosedt())) {
			throw new IllegalArgumentException(
					"Cannot open: today is outside the application window ("
					+ offering.getOpendt() + " to " + offering.getClosedt() + ")");
		}
		
		ProgramModel program = this.programService.getProgByProgCode(offering.getProgcode());
		if(program == null || program.isActive() != 1) {
			throw new IllegalArgumentException(
					"Cannot open: program " + offering.getProgcode() + " is inactive");
		}
		
		if(!this.offeringDAO.openOffering(offering.getOfferno(), offering.getRevno(), today)) {
			throw new IllegalStateException(
					"Offering or program was changed by another user. Please reload");
		}
	}
	
	//Open -> Closed: ends intake; verification, checks, evaluation and decisions continue
	public void closeOffering(OfferingModel offering) throws SQLException{
		this.requireOffering(offering);
		
		if(offering.getStatus() != OfferingStatus.OPEN) {
			throw new IllegalArgumentException(
					"Only Open offerings can be closed (current status: "
					+ offering.getStatus().toDatabaseValue() + ")");
		}
		
		if(!this.offeringDAO.closeOffering(offering.getOfferno(), offering.getRevno())) {
			throw new IllegalStateException("Offering was changed by another user. Please reload");
		}
	}
	
	//Planned / Open / Closed -> Cancelled; the reason is required and saved as the remarks.
	//Existing applications are not changed: staff record explained outcomes for them.
	public void cancelOffering(OfferingModel offering, String reason) throws SQLException{
		this.requireOffering(offering);
		
		if(offering.getStatus() == OfferingStatus.CANCELED) {
			throw new IllegalArgumentException("Offering is already cancelled");
		}
		
		reason = this.requiredText(reason, "Cancellation reason", 255);
		
		if(!this.offeringDAO.cancelOffering(offering.getOfferno(), offering.getRevno(), reason)) {
			throw new IllegalStateException("Offering was changed by another user. Please reload");
		}
	}
	
	//---------------------------------------------------------------------------------
	// Delete
	//---------------------------------------------------------------------------------
	
	//only an erroneous Planned offering without applications
	public void deleteOffering(OfferingModel offering) throws SQLException{
		this.requireOffering(offering);
		
		if(offering.getStatus() != OfferingStatus.PLANNED) {
			throw new IllegalArgumentException(
					"Cannot delete: only Planned offerings can be deleted (current status: "
					+ offering.getStatus().toDatabaseValue() + ")");
		}
		
		boolean success;
		try {
			success = this.offeringDAO.deleteOffering(offering.getOfferno(), offering.getRevno());
		}
		catch(SQLIntegrityConstraintViolationException e) {
			throw new IllegalStateException("Cannot delete: the offering already has applications");
		}
		
		if(!success) {
			throw new IllegalStateException("Offering was changed by another user. Please reload");
		}
	}
	
	//---------------------------------------------------------------------------------
	// Helpers
	//---------------------------------------------------------------------------------
	
	private void requireOffering(OfferingModel offering) {
		if(offering == null) {
			throw new IllegalArgumentException("No offering supplied");
		}
	}
	
	//required text: trimmed, not blank, at most max characters
	private String requiredText(String value, String field, int max) {
		if(value == null || value.trim().isEmpty()) {
			throw new IllegalArgumentException(field + " is required");
		}
		value = value.trim();
		if(value.length() > max) {
			throw new IllegalArgumentException(field + " can't be more than " + max + " characters");
		}
		return value;
	}
	
	//optional text: blank becomes null, at most max characters
	private String optionalText(String value, String field, int max) {
		if(value == null || value.trim().isEmpty()) {
			return null;
		}
		value = value.trim();
		if(value.length() > max) {
			throw new IllegalArgumentException(field + " can't be more than " + max + " characters");
		}
		return value;
	}
	
	public void editOffering(OfferingModel offering, String title,
	        LocalDate opendt, LocalDate closedt,
	        LocalDate coverst, LocalDate coverend,
	        int slots, String remarks) throws SQLException{
		if(offering == null) {
			throw new IllegalArgumentException("offering is required");
		}
		
		if(offering.getStatus() == OfferingStatus.CANCELED) {
			throw new IllegalArgumentException("Cannot edit a Canceled offering");
		}
		
		title = this.requiredText(title, "Title", 120);
		remarks = this.optionalText(remarks, "Remarks", 255);
		
		if(opendt == null || closedt == null || coverst == null || coverend == null) {
			throw new IllegalArgumentException("All four dates are required");
		}
		
		if(opendt == null || closedt == null || coverst == null || coverend == null) {
		    throw new IllegalArgumentException("All four dates are required");
		}
		
		if(closedt.isBefore(opendt)) {
			throw new IllegalArgumentException("closedt can't precede opendt");
		}
		
		OfferingDAO.SubmitRange range = this.offeringDAO.getSubmitDateRange(offering.getOfferno());
		
		LocalDate earliest = range.earliest();
		LocalDate latest = range.latest();
		
		if(earliest != null) { //there's applications
			if(opendt.isAfter(earliest) || closedt.isBefore(latest)) {
				throw new IllegalArgumentException("The new application window excludes existing applications");
			}
		}
		
		if(coverend.isBefore(coverst)) {
			throw new IllegalArgumentException("coverend can't precede coverst");
		}
		
		if(slots <= 0) {
			throw new IllegalArgumentException("Slots should be greater than 0");
		}
		
		if(slots > 65535) {
			throw new IllegalArgumentException("slots can't be more than 65535");
		}
		
		OfferingModel updated = new OfferingModel(
		        offering.getOfferno(),
		        offering.getProgcode(),
		        title,
		        opendt,
		        closedt,
		        coverst,
		        coverend,
		        slots,
		        offering.getStatus(),
		        remarks,
		        offering.getRevno());
		
		boolean success = this.offeringDAO.updateOffering(updated);
		
		if(!success) {
			throw new IllegalArgumentException(
				"Another user edited the offering. Please reload");
		}
	}
}
