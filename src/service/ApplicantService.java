package service;

import model.ApplicantModel;
import dao.*;
import java.sql.*;
import java.util.ArrayList;
import java.time.LocalDate;

public class ApplicantService {
	
	private ApplicantDAO applicantDAO;
	
	public ApplicantService(ApplicantDAO applicantDAO) {
		this.applicantDAO = applicantDAO;
	}
	
	//returns the applicant with this student number, or null if none exists
	public ApplicantModel findByStudno(String studno) throws SQLException {
		if(studno == null || studno.trim().isEmpty()) {
			return null;
		}
		
		return this.applicantDAO.retrieveApplicant(studno.trim());
	}
	
	public ArrayList<ApplicantModel> getAllApplicants() throws SQLException {
		return this.applicantDAO.retrieveAllApplicants();
	}
	
	//search fields required by the spec: student number, name, email, mobile, college, course
	public ArrayList<ApplicantModel> getApplicantsBy(int mode, String identifier) throws SQLException {
		
		if(identifier == null || identifier.trim().isEmpty()) {
			throw new IllegalArgumentException("Search value cannot be empty");
		}
		
		identifier = identifier.trim();
		String query;
		
		switch(mode) {
		
		case 1: //by studno
			query = ApplicantDAO.BASE_SELECT + """
					WHERE ap.studno = ?
					ORDER BY ap.studno
					""";
			break;
			
		case 2: //by name (partial match)
			query = ApplicantDAO.BASE_SELECT + """
					WHERE ap.fullname LIKE ?
					ORDER BY ap.fullname, ap.studno
					""";
			identifier = "%" + identifier + "%";
			break;
			
		case 3: //by email (partial match)
			query = ApplicantDAO.BASE_SELECT + """
					WHERE ap.email LIKE ?
					ORDER BY ap.studno
					""";
			identifier = "%" + identifier + "%";
			break;
			
		case 4: //by mobile (partial match)
			query = ApplicantDAO.BASE_SELECT + """
					WHERE ap.mobile LIKE ?
					ORDER BY ap.studno
					""";
			identifier = "%" + identifier + "%";
			break;
			
		case 5: //by college: exact college code or partial college name
			query = ApplicantDAO.BASE_SELECT + """
					WHERE c.collcode = ? OR c.collname LIKE ?
					ORDER BY ap.studno
					""";
			return this.applicantDAO.getApplicantsBy(query, identifier, "%" + identifier + "%");
			
		case 6: //by course (partial match)
			query = ApplicantDAO.BASE_SELECT + """
					WHERE ap.course LIKE ?
					ORDER BY ap.studno
					""";
			identifier = "%" + identifier + "%";
			break;
			
		default:
			throw new IllegalArgumentException("Invalid Search mode!");
		}
		
		return this.applicantDAO.getApplicantsBy(query, identifier);
	}
	
	//saved name of a college, or null when the code doesn't exist (for the menus)
	public String getCollegeName(String collcode) throws SQLException {
		if(collcode == null || collcode.trim().isEmpty()) {
			return null;
		}
		return this.applicantDAO.getCollegeName(collcode.trim());
	}
	
	//applicants whose name contains every word of the given name, in any order and any case
	//("Ana Santos" finds "Santos, Ana" and "Ana Marie Santos"), for the review before registering
	public ArrayList<ApplicantModel> findSimilarNames(String fullname) throws SQLException {
		ArrayList<ApplicantModel> similar = new ArrayList<>();
		if(fullname == null || fullname.trim().isEmpty()) {
			return similar;
		}
		
		String[] words = fullname.trim().toLowerCase().split("[\\s,.]+");
		String lastWord = words[words.length - 1];
		
		for(ApplicantModel candidate : this.getApplicantsBy(2, lastWord)) {
			String name = candidate.getFullname().toLowerCase();
			boolean all = true;
			for(String word : words) {
				if(!word.isEmpty() && !name.contains(word)) {
					all = false;
					break;
				}
			}
			if(all) {
				similar.add(candidate);
			}
		}
		return similar;
	}
	
	//---------------------------------------------------------------------------------
	// Register
	//---------------------------------------------------------------------------------
	
	/*
	 * Registers an applicant; revno starts at 1. Mobile is optional.
	 * regdate: the actual office-registration date, not in the future (null = today).
	 * College: if collcode exists, collname may be blank but must match the saved name if given
	 * (one current name per college code). If collcode is new, collname is required and the college
	 * is created together with the applicant.
	 * Name and contact details are not unique: similar names are reviewed in the menu, never merged.
	 */
	public void registerApplicant(String studno, String fullname, String email, String mobile,
			LocalDate regdate, String collcode, String collname, String course) throws SQLException {
		
		studno = this.requiredText(studno, "Student number", 12);
		if(this.applicantDAO.retrieveApplicant(studno) != null) {
			throw new IllegalArgumentException("Student number " + studno + " is already registered");
		}
		
		fullname = this.requiredText(fullname, "Full name", 100);
		email = this.validEmail(email);
		mobile = this.validMobile(mobile);
		regdate = this.validRegdate(regdate);
		collcode = this.requiredText(collcode, "College code", 8);
		course = this.requiredText(course, "Course", 100);
		
		String newCollegeName = this.resolveCollege(collcode, collname, true);
		
		ApplicantModel applicant = new ApplicantModel(studno, fullname, email, mobile,
				regdate, collcode, course, 1);
		
		try {
			this.applicantDAO.insertApplicant(applicant, newCollegeName);
		}
		catch(SQLIntegrityConstraintViolationException e) {
			throw new IllegalArgumentException(
					"Student number " + studno + " (or college " + collcode + ") was just registered by another user");
		}
	}
	
	//---------------------------------------------------------------------------------
	// Update
	//---------------------------------------------------------------------------------
	
	/*
	 * Corrects current contact and academic details. The student number is protected.
	 * applicant: the record the user loaded (its revno guards against stale edits).
	 * A registration-date correction can't place an existing submission before registration.
	 * College: must be an existing college code (college names are not changed here).
	 */
	public void updateApplicant(ApplicantModel applicant, String fullname, String email, String mobile,
			LocalDate regdate, String collcode, String course) throws SQLException {
		
		if(applicant == null) {
			throw new IllegalArgumentException("No applicant supplied");
		}
		
		fullname = this.requiredText(fullname, "Full name", 100);
		email = this.validEmail(email);
		mobile = this.validMobile(mobile);
		if(regdate == null) {
			throw new IllegalArgumentException("Registration date is required");
		}
		regdate = this.validRegdate(regdate);
		collcode = this.requiredText(collcode, "College code", 8);
		course = this.requiredText(course, "Course", 100);
		
		this.resolveCollege(collcode, null, false);
		
		ApplicantModel updated = new ApplicantModel(applicant.getStudno(), fullname, email, mobile,
				regdate, collcode, course, applicant.getRevno());
		
		if(!this.applicantDAO.updateApplicant(updated)) {
			throw new IllegalStateException("Applicant was changed or deleted by another user. Please reload");
		}
	}
	
	//---------------------------------------------------------------------------------
	// Delete
	//---------------------------------------------------------------------------------
	
	//only an erroneous registration without applications (completed or unsuccessful
	//applications don't justify deleting the applicant)
	public void deleteApplicant(ApplicantModel applicant) throws SQLException {
		if(applicant == null) {
			throw new IllegalArgumentException("No applicant supplied");
		}
		
		int applications = this.applicantDAO.countApplications(applicant.getStudno());
		if(applications > 0) {
			throw new IllegalArgumentException(
					"Cannot delete: the applicant has " + applications + " application(s)");
		}
		
		boolean success;
		try {
			success = this.applicantDAO.deleteApplicant(applicant.getStudno(), applicant.getRevno());
		}
		catch(SQLIntegrityConstraintViolationException e) {
			//an application was submitted at the same moment
			throw new IllegalArgumentException("Cannot delete: the applicant has applications");
		}
		
		if(!success) {
			throw new IllegalStateException("Applicant was changed or deleted by another user. Please reload");
		}
	}
	
	//---------------------------------------------------------------------------------
	// Helpers
	//---------------------------------------------------------------------------------
	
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
	
	//required, <= 120, one @ with text on both sides and a dot in the domain, no spaces
	private String validEmail(String email) {
		email = this.requiredText(email, "Email", 120);
		if(!email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
			throw new IllegalArgumentException("Email must look like name@example.com");
		}
		return email;
	}
	
	//optional (blank -> null), <= 24, digits with optional + - ( ) and spaces
	private String validMobile(String mobile) {
		if(mobile == null || mobile.trim().isEmpty()) {
			return null;
		}
		mobile = mobile.trim();
		if(mobile.length() > 24) {
			throw new IllegalArgumentException("Mobile can't be more than 24 characters");
		}
		if(!mobile.matches("[0-9+()\\- ]+") || !mobile.matches(".*[0-9].*")) {
			throw new IllegalArgumentException("Mobile may only contain digits, spaces and + - ( )");
		}
		return mobile;
	}
	
	//actual registration date: null = today; never in the future
	private LocalDate validRegdate(LocalDate regdate) {
		if(regdate == null) {
			return LocalDate.now();
		}
		if(regdate.isAfter(LocalDate.now())) {
			throw new IllegalArgumentException("Registration date can't be in the future");
		}
		return regdate;
	}
	
	/*
	 * College rules. Returns the name to create a NEW college with, or null when the college exists.
	 * Existing code: a given name must match the saved one. New code: only when allowNew, name required.
	 */
	private String resolveCollege(String collcode, String collname, boolean allowNew) throws SQLException {
		String savedName = this.applicantDAO.getCollegeName(collcode);
		
		if(collname != null && collname.trim().isEmpty()) {
			collname = null;
		}
		
		if(savedName != null) {
			if(collname != null && !collname.trim().equalsIgnoreCase(savedName)) {
				throw new IllegalArgumentException("College " + collcode + " is already named \"" + savedName
						+ "\". Leave the name blank or use the saved name");
			}
			return null;
		}
		
		if(!allowNew) {
			throw new IllegalArgumentException("College " + collcode + " doesn't exist");
		}
		if(collname == null) {
			throw new IllegalArgumentException("College " + collcode + " is new: its name is required");
		}
		return this.requiredText(collname, "College name", 100);
	}
}
