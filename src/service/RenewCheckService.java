package service;

import model.*;
import enums.*;
import dao.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.sql.*;
import java.util.ArrayList;
import java.time.format.DateTimeParseException;

public class RenewCheckService {

	private ApplicationService applicationService;
	private OfferingService offeringService;
	private ProgramService programService;
	private RenewCheckDAO renewCheckDao;

	public RenewCheckService(ApplicationService applicationService, OfferingService offeringService,
			ProgramService programService, RenewCheckDAO renewCheckDao) {
		this.applicationService = applicationService;
		this.offeringService = offeringService;
		this.programService = programService;
		this.renewCheckDao = renewCheckDao;
	}

	/*
	 * Records the renewal (continuation) check of a Submitted Renewal application.
	 * checkdt: blank (null) means today.
	 * notes: required for Ineligible, optional for Eligible.
	 * Returns the issued check number so the UI can show it.
	 */
	public String createCheck(String appno, String awardref, int units, BigDecimal gpa,
			LocalDate checkdt, String checkby, RenewalResult result, String notes) throws SQLException{

		//application: exists, Submitted
		if(appno == null || appno.trim().isEmpty()) {
			throw new IllegalArgumentException("Application number is required");
		}
		appno = appno.trim();

		ApplicationModel application = this.applicationService.findByAppno(appno);
		if(application == null) {
			throw new IllegalArgumentException("No application found!");
		}
		if(application.getStatus() != ApplicationStatus.SUBMITTED) {
			throw new IllegalArgumentException(
					"Renewal checks can only be recorded while the application is Submitted (current status: "
					+ application.getStatus().toDatabaseValue() + ")");
		}

		//program: Renewal only (FirstAward applications are not eligible for renewal checks)
		ProgramModel program = this.getProgramOf(application);
		if(program.getProgtype() != ProgramType.RENEWAL) {
			throw new IllegalArgumentException(
					"Renewal checks only apply to Renewal programs (this application is FirstAward)");
		}

		//one current check per application; checked here for a clear message,
		//the UNIQUE(appno) constraint still guards against two staff saving at once
		if(this.renewCheckDao.findByAppno(appno) != null) {
			throw new IllegalArgumentException(
					"This application already has a renewal check. Edit the existing check instead");
		}

		//all field rules shared with editCheck (trims values, applies the program thresholds)
		RenewCheckModel valid = this.validateFields(null, application, program, awardref, units, gpa,
				checkdt, checkby, result, notes, 1);
		
		//insert; retry if another save took the same generated checkno at the same moment
		for(int attempt = 1; attempt <= 10; attempt++) {
			String checkno = this.generateCheckno();
			RenewCheckModel check = new RenewCheckModel(
					checkno, appno, valid.getAwardref(), valid.getUnits(), valid.getGpa(),
					valid.getCheckdt(), valid.getCheckby(), valid.getResult(), valid.getNotes());

			boolean success;
			try {
				success = this.renewCheckDao.insertRenewCheck(check);
			}
			catch(SQLIntegrityConstraintViolationException e) {
				//UNIQUE(appno): someone else recorded a check for this application first
				if(this.renewCheckDao.findByAppno(appno) != null) {
					throw new IllegalArgumentException(
							"This application already has a renewal check. Edit the existing check instead");
				}
				//otherwise the generated checkno collided with another save: wait briefly, then retry
				//with a fresh number (the short random pause keeps simultaneous saves from colliding again)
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
						"Application was changed by another user (no longer Submitted). Please reload");
			}
			return checkno;
		}

		throw new IllegalStateException("Could not issue a check number. Please try again");
	}

	//RC + current year + 4-digit sequence, e.g. RC20260001 (same scheme as the seed data)
	private String generateCheckno() throws SQLException{
		int year = LocalDate.now().getYear();
		String latest = this.renewCheckDao.getLatestCheckno(year);

		if(latest == null) {
			return "RC" + year + "0001";
		}

		int seq = Integer.parseInt(latest.substring(6)) + 1;
		return "RC" + year + String.format("%04d", seq);
	}

	//application -> offering -> program (public so the menu can show the program's thresholds)
	public ProgramModel getProgramOf(ApplicationModel application) throws SQLException{
		OfferingModel offering = this.offeringService.getOfferingByOfferno(application.getOfferno());
		if(offering == null) {
			throw new IllegalStateException("Offering not found for application " + application.getAppno());
		}
		ProgramModel program = this.programService.getProgByProgCode(offering.getProgcode());
		if(program == null) {
			throw new IllegalStateException("Program not found for offering " + offering.getOfferno());
		}
		return program;
	}
	
	/*
	 * Edit (correct) an existing renewal check while its application is Submitted.
	 * check: the check the user loaded; its revno is the stale-edit guard.
	 * checkno and appno never change. All new values go through the same rules as createCheck.
	 * An Evaluated application needs the correction that also clears the evaluation;
	 * final applications block check changes.
	 */
	public void editCheck(RenewCheckModel check, String awardref, int units,
			BigDecimal gpa, LocalDate checkdt, String checkby,
			RenewalResult result, String notes) throws SQLException{
		
		if(check == null) {
			throw new IllegalArgumentException("No renewal check supplied");
		}
		
		ApplicationModel application = this.applicationService.findByAppno(check.getAppno());
		if(application == null) {
			throw new IllegalArgumentException("No application found!");
		}
		if(application.getStatus() != ApplicationStatus.SUBMITTED) {
			throw new IllegalArgumentException(
					"Renewal checks can only be edited while the application is Submitted (current status: "
					+ application.getStatus().toDatabaseValue() + ")");
		}
		
		ProgramModel program = this.getProgramOf(application);
		
		//same checkno/appno, new values, and the revno the user loaded
		RenewCheckModel updated = this.validateFields(check.getCheckno(), application, program,
				awardref, units, gpa, checkdt, checkby, result, notes, check.getRevno());
		
		if(!this.renewCheckDao.updateRenewCheck(updated)) {
			throw new IllegalStateException(
					"Renewal check or application was changed by another user. Please reload");
		}
	}
	
	/*
	 * Field rules shared by createCheck and editCheck.
	 * Returns a model holding the cleaned (trimmed / defaulted) values.
	 */
	private RenewCheckModel validateFields(String checkno, ApplicationModel application, ProgramModel program,
			String awardref, int units, BigDecimal gpa, LocalDate checkdt, String checkby,
			RenewalResult result, String notes, int revno) {
		
		//prior-award reference: required, <= 40
		if(awardref == null || awardref.trim().isEmpty()) {
			throw new IllegalArgumentException("Prior award reference is required");
		}
		awardref = awardref.trim();
		if(awardref.length() > 40) {
			throw new IllegalArgumentException("Prior award reference can't be more than 40 characters");
		}
		
		//units: nonnegative whole number (0 is a real, failed continuation condition)
		if(units < 0) {
			throw new IllegalArgumentException("Units can't be negative");
		}
		if(units > 65535) {	//SMALLINT UNSIGNED limit
			throw new IllegalArgumentException("Units value is too large");
		}
		
		//gpa: 1.00 - 5.00, at most 2 decimal places (column is DECIMAL(4,2))
		if(gpa == null) {
			throw new IllegalArgumentException("GPA is required");
		}
		if(gpa.compareTo(BigDecimal.ONE) < 0 || gpa.compareTo(new BigDecimal("5")) > 0) {
			throw new IllegalArgumentException("GPA must be between 1.00 and 5.00");
		}
		if(gpa.stripTrailingZeros().scale() > 2) {
			throw new IllegalArgumentException("GPA can have at most 2 decimal places");
		}
		
		//check date: blank = today; not before submission, not in the future
		if(checkdt == null) {
			checkdt = LocalDate.now();
		}
		if(checkdt.isAfter(LocalDate.now())) {
			throw new IllegalArgumentException("Check date can't be in the future");
		}
		if(checkdt.isBefore(application.getSubmitdt())) {
			throw new IllegalArgumentException(
					"Check date can't precede the application's submission date (" + application.getSubmitdt() + ")");
		}
		
		//responsible staff: required, <= 100
		if(checkby == null || checkby.trim().isEmpty()) {
			throw new IllegalArgumentException("Checked by (staff name) is required");
		}
		checkby = checkby.trim();
		if(checkby.length() > 100) {
			throw new IllegalArgumentException("Checked by can't be more than 100 characters");
		}
		
		//result: required
		if(result == null) {
			throw new IllegalArgumentException("Result (Eligible or Ineligible) is required");
		}
		
		//notes: blank -> null; required for Ineligible; <= 255
		if(notes != null) {
			notes = notes.trim();
			if(notes.isEmpty()) {
				notes = null;
			}
		}
		if(result == RenewalResult.INELIGIBLE && notes == null) {
			throw new IllegalArgumentException("Notes must explain an Ineligible result");
		}
		if(notes != null && notes.length() > 255) {
			throw new IllegalArgumentException("Notes can't be more than 255 characters");
		}
		
		//Eligible must actually meet the program's thresholds.
		//(Ineligible with passing numbers is allowed: e.g. invalid prior-award evidence, explained in notes.)
		if(result == RenewalResult.ELIGIBLE) {
			Integer minunits = program.getMinunits();
			BigDecimal maxgpa = program.getMaxgpa();
			if(minunits == null || maxgpa == null) {
				throw new IllegalStateException("Program " + program.getProgcode() + " has no renewal thresholds");
			}
			if(units < minunits) {
				throw new IllegalArgumentException(
						"Cannot mark Eligible: units (" + units + ") are below the program minimum (" + minunits + ")");
			}
			if(gpa.compareTo(maxgpa) > 0) {
				throw new IllegalArgumentException(
						"Cannot mark Eligible: GPA (" + gpa + ") is above the program maximum (" + maxgpa + ")");
			}
		}
		
		return new RenewCheckModel(checkno, application.getAppno(), awardref, units, gpa,
				checkdt, checkby, result, notes, revno);
	}
	
	public void editCheckWithCorrection(RenewCheckModel check, String awardref, int units,
	        BigDecimal gpa, LocalDate checkdt, String checkby,
	        RenewalResult result, String notes) throws SQLException{
		if (check == null) {
			throw new IllegalArgumentException("No renewal check supplied");
		}
		
		ApplicationModel application = this.applicationService.findByAppno(check.getAppno());
		if (application == null) {
			throw new IllegalArgumentException("No application found for this check");
		}
		
		if(application.getStatus() != ApplicationStatus.EVALUATED) {
			throw new IllegalArgumentException("This edit only applies to evaluated applications");
		}
		
		ProgramModel program = this.getProgramOf(application);
		
		//same checkno/appno, new values, and the revno the user loaded
		RenewCheckModel updated = this.validateFields(check.getCheckno(), application, program,
				awardref, units, gpa, checkdt, checkby, result, notes, check.getRevno());
		
		boolean success = this.renewCheckDao.editAfterEvaluation(updated, application);
		
		if(!success) {
			throw new IllegalArgumentException(
					"Another user edited the check or evaluation. Please reload");
		}
	}
	
	//---------------------------------------------------------------------------------
	// Deletion
	//---------------------------------------------------------------------------------
	
	//removes an erroneous check; only while the application is Submitted
	//(a check behind an evaluation, or on a final application, is kept)
	public void deleteCheck(RenewCheckModel check) throws SQLException{
		if(check == null) {
			throw new IllegalArgumentException("No renewal check supplied");
		}
		
		ApplicationModel application = this.applicationService.findByAppno(check.getAppno());
		if(application == null) {
			throw new IllegalArgumentException("No application found for this check");
		}
		if(application.getStatus() != ApplicationStatus.SUBMITTED) {
			throw new IllegalArgumentException(
					"Cannot delete: renewal checks can only be deleted while the application is Submitted (current status: "
					+ application.getStatus().toDatabaseValue() + ")");
		}
		
		if(!this.renewCheckDao.deleteRenewCheck(check)) {
			throw new IllegalStateException(
					"Renewal check or application was changed by another user. Please reload");
		}
	}
	
	//---------------------------------------------------------------------------------
	// Retrieval and search
	//---------------------------------------------------------------------------------
	
	public RenewCheckModel findByAppno(String appno) throws SQLException{
		if(appno == null || appno.trim().isEmpty()) {
			return null;
		}
		return this.renewCheckDao.findByAppno(appno.trim());
	}
	
	public RenewCheckModel findByCheckno(String checkno) throws SQLException{
		if(checkno == null || checkno.trim().isEmpty()) {
			return null;
		}
		return this.renewCheckDao.findByCheckno(checkno.trim());
	}
	
	/*
	 * Search modes:
	 * 1 check reference (checkno)    4 check date range
	 * 2 application (appno)          5 result (Eligible / Ineligible)
	 * 3 student (studno or name)
	 * progcode: when not null, only checks of applications under that program are returned
	 */
	public ArrayList<RenewCheckModel> getChecksBy(
			int mode, String identifier, String from, String to, String progcode) throws SQLException{
		
		if(mode != 4) {
			if(identifier == null || identifier.trim().isEmpty()) {
				throw new IllegalArgumentException("Search value cannot be empty");
			}
			identifier = identifier.trim();
		}
		
		String where;
		ArrayList<String> params = new ArrayList<>();
		
		switch(mode) {
		case 1: //by check reference
			where = "WHERE c.checkno = ?";
			params.add(identifier);
			break;
			
		case 2: //by application
			where = "WHERE c.appno = ?";
			params.add(identifier);
			break;
			
		case 3: //by student number or name (partial)
			where = "WHERE (a.studno = ? OR ap.fullname LIKE ?)";
			params.add(identifier);
			params.add("%" + identifier + "%");
			break;
			
		case 4: //by check date range
			this.validateDateRange(from, to);
			where = "WHERE c.checkdt BETWEEN ? AND ?";
			params.add(from.trim());
			params.add(to.trim());
			break;
			
		case 5: //by result; fromDatabaseValue rejects anything but Eligible/Ineligible
			where = "WHERE c.result = ?";
			params.add(RenewalResult.fromDatabaseValue(identifier).toDatabaseValue());
			break;
			
		default:
			throw new IllegalArgumentException("Invalid search mode!");
		}
		
		if(progcode != null) {
			where += " AND o.progcode = ?";
			params.add(progcode);
		}
		
		String query = RenewCheckDAO.BASE_SELECT + where + " ORDER BY c.checkno";
		return this.renewCheckDao.getChecksBy(query, params.toArray(new String[0]));
	}
	
	//search across all programs
	public ArrayList<RenewCheckModel> getChecksBy(
			int mode, String identifier, String from, String to) throws SQLException{
		return this.getChecksBy(mode, identifier, from, to, null);
	}
	
	//checks under a program that can still be edited (application Submitted or Evaluated)
	public ArrayList<RenewCheckModel> getEditableChecks(String progcode) throws SQLException{
		String query = RenewCheckDAO.BASE_SELECT + """
				WHERE o.progcode = ?
				AND a.status IN ('Submitted', 'Evaluated')
				ORDER BY c.checkno
				""";
		return this.renewCheckDao.getChecksBy(query, progcode);
	}
	
	//Submitted applications under a program that do not have a renewal check yet
	public ArrayList<ApplicationModel> getApplicationsAwaitingCheck(String progcode) throws SQLException{
		ArrayList<ApplicationModel> awaiting = new ArrayList<>();
		for(ApplicationModel application : this.applicationService.getApplicationsBy(5, progcode, null, null)) {
			if(application.getStatus() == ApplicationStatus.SUBMITTED
					&& this.renewCheckDao.findByAppno(application.getAppno()) == null) {
				awaiting.add(application);
			}
		}
		return awaiting;
	}
	
	private void validateDateRange(String from, String to) {
		LocalDate start;
		LocalDate end;
		try {
			start = LocalDate.parse(from.trim());
			end = LocalDate.parse(to.trim());
		}
		catch(NullPointerException | DateTimeParseException e) {
			throw new IllegalArgumentException("Dates must use the format YYYY-MM-DD");
		}
		if(end.isBefore(start)) {
			throw new IllegalArgumentException("End date cannot be before start date");
		}
	}
}
