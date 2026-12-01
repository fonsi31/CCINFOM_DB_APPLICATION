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
	
	public boolean registerApplicant(
			String studno, String fullname, String email,
			String mobile, LocalDate regdate,
			String collcode, String course) throws SQLException {

		//remove unnecessary spaces
		studno = studno == null ? "" : studno.trim();
		fullname = fullname == null ? "" : fullname.trim();
		email = email == null ? "" : email.trim();
		mobile = mobile == null ? "" : mobile.trim();
		collcode = collcode == null ? "" : collcode.trim().toUpperCase();
		course = course == null ? "" : course.trim();

		//validate required fields
		if (studno.isEmpty() || fullname.isEmpty() ||
			email.isEmpty() || collcode.isEmpty() || course.isEmpty()) {
			throw new IllegalArgumentException("Required fields cannot be empty.");
		}

		//validate database field lengths
		if (studno.length() > 12 || fullname.length() > 100 ||
			email.length() > 120 || mobile.length() > 24 ||
			collcode.length() > 8 || course.length() > 100) {
			throw new IllegalArgumentException("One or more fields exceed the allowed length.");
		}

		//validate email
		if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
			throw new IllegalArgumentException("Invalid email address.");
		}

		//validate registration date
		if (regdate == null || regdate.isAfter(LocalDate.now())) {
			throw new IllegalArgumentException("Invalid registration date.");
		}

		//prevent duplicate student numbers
		if (applicantDAO.retrieveApplicant(studno) != null) {
			throw new IllegalArgumentException("Student number is already registered.");
		}

		//validate college reference
		if (!applicantDAO.collegeExists(collcode)) {
			throw new IllegalArgumentException("College code does not exist.");
		}

		//create applicant model
		ApplicantModel applicant = new ApplicantModel(
				studno, fullname, email, regdate, collcode, course
		);

		if (mobile.isEmpty()) {
			applicant.setMobile(null);
		}
		else {
			applicant.setMobile(mobile);
		}

		return applicantDAO.insertApplicant(applicant);
	}	
	

	public boolean editApplicant(
			ApplicantModel current, String fullname, String email,
			String mobile, LocalDate regdate,
			String collcode, String course) throws SQLException {

		if (current == null) {
			throw new IllegalArgumentException("Applicant not found.");
		}

		if (fullname == null || email == null ||
			collcode == null || course == null) {
			throw new IllegalArgumentException("Required fields cannot be empty.");
		}

		fullname = fullname.trim();
		email = email.trim();
		collcode = collcode.trim().toUpperCase();
		course = course.trim();

		if (mobile != null) {
			mobile = mobile.trim();

			if (mobile.isEmpty()) {
				mobile = null;
			}
		}

		//required fields
		if (fullname.isEmpty() || email.isEmpty() ||
			collcode.isEmpty() || course.isEmpty()) {
			throw new IllegalArgumentException("Required fields cannot be empty.");
		}

		//field lengths
		if (fullname.length() > 100 || email.length() > 120 ||
			collcode.length() > 8 || course.length() > 100) {
			throw new IllegalArgumentException("One or more fields exceed the allowed length.");
		}

		if (mobile != null && mobile.length() > 24) {
			throw new IllegalArgumentException("Mobile number is too long.");
		}

		//email validation
		if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
			throw new IllegalArgumentException("Invalid email address.");
		}

		//registration date validation
		if (regdate == null || regdate.isAfter(LocalDate.now())) {
			throw new IllegalArgumentException("Invalid registration date.");
		}

		//college validation
		if (!applicantDAO.collegeExists(collcode)) {
			throw new IllegalArgumentException("College code does not exist.");
		}

		//retain original student number and revision
		ApplicantModel updated = new ApplicantModel(
				current.getStudno(), fullname, email, mobile,
				regdate, collcode, course, current.getRevno()
		);

		if (!applicantDAO.updateApplicant(updated)) {
			throw new IllegalStateException(
					"Applicant was modified by another user, or registration date " +
					"conflicts with an existing submission. Please reload."
			);
		}

		return true;
	}
	
	public boolean deleteApplicant(ApplicantModel applicant) throws SQLException {
		if (applicant == null) {
			throw new IllegalArgumentException("Applicant not found.");
		}

		return applicantDAO.deleteApplicant(applicant);
	}	
}
