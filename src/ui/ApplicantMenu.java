package ui;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Scanner;

import model.*;
import service.*;
import util.ConsoleInput;
import util.InputValidator;
import util.TerminalManager;

/**
 * Applicant registration management (Member 1): register, search, view, edit, delete.
 * Collects input, calls ApplicantService and shows results; the rules live in the service.
 */
public class ApplicantMenu {
	private Scanner sc;
	private ApplicantService applicantService;
	private ApplicationService applicationService;

	public ApplicantMenu(Scanner sc, ApplicantService applicantService, ApplicationService applicationService){
		this.sc = sc;
		this.applicantService = applicantService;
		this.applicationService = applicationService;
	}

	public void start() {
		while(true) {
			manageApplicantsMenu();
			System.out.print("Enter choice: ");
			int choice = InputValidator.getValidInt(sc, 0, 5);

			switch(choice) {
				case 1: this.registerApplicant(); break;
				case 2: this.searchApplicants();  break;
				case 3: this.editApplicant();     break;
				case 4: this.deleteApplicant();   break;
				case 5: this.viewApplicant();     break;
				case 0: return;
				default:
					System.out.println("Invalid input.");
					TerminalManager.pause(sc);
			}
		}
	}

	public void manageApplicantsMenu(){
		TerminalManager.clearScreen();
		System.out.println("Manage Applicants: ");
		System.out.println("[1] Register Applicant");
		System.out.println("[2] Search Applicants");
		System.out.println("[3] Edit Applicant");
		System.out.println("[4] Delete Applicant");
		System.out.println("[5] View Applicant (profile and applications)");
		System.out.println("[0] Back to Main Menu");
	}

	//---------------------------------------------------------------------------------
	// [1] Register
	//---------------------------------------------------------------------------------

	private void registerApplicant() {
		TerminalManager.clearScreen();
		System.out.println("============= Register Applicant =============");

		try {
			String studno = ConsoleInput.text(sc, "Student number: ", null);
			ApplicantModel existing = this.applicantService.findByStudno(studno);
			if(existing != null) {
				System.out.println("Student number " + studno + " is already registered:");
				this.showApplicant(existing);
				TerminalManager.pause(sc);
				return;
			}

			String fullname = ConsoleInput.text(sc, "Full name: ", null);

			//similar names are reviewed by staff, never merged automatically
			ArrayList<ApplicantModel> similar = this.applicantService.findSimilarNames(fullname);
			if(!similar.isEmpty()) {
				System.out.println();
				System.out.println("Applicants with a similar name already exist. Check their student numbers:");
				displayApplicants(similar);
				if(!ConsoleInput.confirm(sc, "Register " + fullname + " as a NEW applicant anyway?")) {
					System.out.println("Cancelled.");
					TerminalManager.pause(sc);
					return;
				}
			}

			String email = ConsoleInput.text(sc, "Email: ", null);
			String mobile = ConsoleInput.optionalText(sc, "Mobile (optional): ", null);
			LocalDate regdate = this.promptRegdate();

			String collcode = ConsoleInput.text(sc, "College code: ", null);
			String collname = null;
			String savedName = this.applicantService.getCollegeName(collcode);
			if(savedName != null) {
				System.out.println("   College: " + savedName);
			}
			else {
				System.out.println("   New college code.");
				collname = ConsoleInput.text(sc, "College name: ", null);
			}

			String course = ConsoleInput.text(sc, "Course (degree program): ", null);

			this.applicantService.registerApplicant(studno, fullname, email, mobile, regdate,
					collcode, collname, course);
			System.out.println("Applicant " + studno.trim() + " registered.");
		}
		catch(IllegalArgumentException | IllegalStateException e) {
			System.out.println(e.getMessage());
		}
		catch(SQLException e) {
			System.out.println("Database error " + e.getMessage());
		}
		TerminalManager.pause(sc);
	}

	//---------------------------------------------------------------------------------
	// [2] Search
	//---------------------------------------------------------------------------------

	private void searchApplicants() {
		while(true) {
			TerminalManager.clearScreen();
			System.out.println("Search applicants by:");
			System.out.println("[1] student number");
			System.out.println("[2] name");
			System.out.println("[3] email");
			System.out.println("[4] mobile");
			System.out.println("[5] college (code or name)");
			System.out.println("[6] course");
			System.out.println("[0] back");
			System.out.print("Enter choice: ");
			int mode = InputValidator.getValidInt(sc, 0, 6);

			if(mode == -1) {
				System.out.println("Invalid input.");
				TerminalManager.pause(sc);
				continue;
			}
			if(mode == 0) {
				return;
			}

			System.out.print("Enter search value: ");
			String identifier = sc.nextLine();

			try {
				ArrayList<ApplicantModel> applicants = this.applicantService.getApplicantsBy(mode, identifier);
				System.out.println();
				System.out.println(applicants.size() + " applicant(s) found");
				displayApplicants(applicants);
			}
			catch(IllegalArgumentException e) {
				System.out.println(e.getMessage());
			}
			catch(SQLException e) {
				System.out.println("Database error " + e.getMessage());
			}
			TerminalManager.pause(sc);
		}
	}

	//---------------------------------------------------------------------------------
	// [3] Edit
	//---------------------------------------------------------------------------------

	private void editApplicant() {
		TerminalManager.clearScreen();
		System.out.println("============= Edit Applicant =============");
		ApplicantModel applicant = pickApplicant(sc, this.applicantService);
		if(applicant == null) {
			return;
		}

		try {
			this.showApplicant(applicant);
			System.out.println("Press Enter to keep the current value. Mobile: type - to clear.");
			System.out.println("(The student number can't change. The registration date can't move after any submission.)");
			System.out.println();

			String fullname = ConsoleInput.text(sc, "Full name [" + applicant.getFullname() + "]: ", applicant.getFullname());
			String email = ConsoleInput.text(sc, "Email [" + applicant.getEmail() + "]: ", applicant.getEmail());
			String mobile = ConsoleInput.optionalText(sc,
					"Mobile [" + (applicant.getMobile() == null ? "" : applicant.getMobile()) + "]: ", applicant.getMobile());
			LocalDate regdate = ConsoleInput.date(sc, "Registration date [" + applicant.getRegdate() + "]: ", applicant.getRegdate());
			String collcode = ConsoleInput.text(sc, "College code [" + applicant.getCollcode() + "]: ", applicant.getCollcode());
			String course = ConsoleInput.text(sc, "Course [" + applicant.getCourse() + "]: ", applicant.getCourse());

			this.applicantService.updateApplicant(applicant, fullname, email, mobile, regdate, collcode, course);
			System.out.println("Applicant " + applicant.getStudno() + " updated.");
		}
		catch(IllegalArgumentException | IllegalStateException e) {
			System.out.println(e.getMessage());
		}
		catch(SQLException e) {
			System.out.println("Database error " + e.getMessage());
		}
		TerminalManager.pause(sc);
	}

	//---------------------------------------------------------------------------------
	// [4] Delete
	//---------------------------------------------------------------------------------

	private void deleteApplicant() {
		TerminalManager.clearScreen();
		System.out.println("============= Delete Applicant =============");
		ApplicantModel applicant = pickApplicant(sc, this.applicantService);
		if(applicant == null) {
			return;
		}

		try {
			this.showApplicant(applicant);
			if(!ConsoleInput.confirm(sc, "Delete applicant " + applicant.getStudno()
					+ "? Only an erroneous registration without applications can be deleted.")) {
				System.out.println("Cancelled.");
				TerminalManager.pause(sc);
				return;
			}

			this.applicantService.deleteApplicant(applicant);
			System.out.println("Applicant " + applicant.getStudno() + " deleted.");
		}
		catch(IllegalArgumentException | IllegalStateException e) {
			System.out.println(e.getMessage());
		}
		catch(SQLException e) {
			System.out.println("Database error " + e.getMessage());
		}
		TerminalManager.pause(sc);
	}

	//---------------------------------------------------------------------------------
	// [5] View
	//---------------------------------------------------------------------------------

	private void viewApplicant() {
		TerminalManager.clearScreen();
		System.out.println("============= View Applicant =============");
		ApplicantModel applicant = pickApplicant(sc, this.applicantService);
		if(applicant == null) {
			return;
		}

		try {
			this.showApplicant(applicant);
		}
		catch(SQLException e) {
			System.out.println("Database error " + e.getMessage());
		}
		TerminalManager.pause(sc);
	}

	//---------------------------------------------------------------------------------
	// Shared helpers
	//---------------------------------------------------------------------------------

	/*
	 * Finds one applicant: an exact student number selects it directly; anything else is searched
	 * as part of a name, and the matches are listed so staff can pick by student number.
	 * Returns null when the user goes back (0). Also used by Create Application.
	 */
	public static ApplicantModel pickApplicant(Scanner sc, ApplicantService applicantService) {
		while(true) {
			System.out.print("Enter student number, or part of a name to search (0 to go back): ");
			String input = sc.nextLine().trim();
			if(input.equals("0")) {
				return null;
			}
			if(input.isEmpty()) {
				continue;
			}

			try {
				ApplicantModel applicant = applicantService.findByStudno(input);
				if(applicant != null) {
					return applicant;
				}

				ArrayList<ApplicantModel> matches = applicantService.getApplicantsBy(2, input);
				if(matches.isEmpty()) {
					System.out.println("No applicant has student number or name matching \"" + input + "\".");
				}
				else {
					System.out.println(matches.size() + " applicant(s) match. Enter one of these student numbers:");
					displayApplicants(matches);
				}
			}
			catch(IllegalArgumentException e) {
				System.out.println(e.getMessage());
			}
			catch(SQLException e) {
				System.out.println("Database error " + e.getMessage());
			}
		}
	}

	//saved profile values and application references (spec: "Selection loads saved profile
	//values and application references")
	private void showApplicant(ApplicantModel a) throws SQLException {
		String collegeName = this.applicantService.getCollegeName(a.getCollcode());

		System.out.println();
		System.out.println("Student number:    " + a.getStudno());
		System.out.println("Full name:         " + a.getFullname());
		System.out.println("Email:             " + a.getEmail());
		System.out.println("Mobile:            " + (a.getMobile() == null ? "-" : a.getMobile()));
		System.out.println("Registered:        " + a.getRegdate());
		System.out.println("College:           " + a.getCollcode() + (collegeName == null ? "" : " - " + collegeName));
		System.out.println("Course:            " + a.getCourse());

		ArrayList<ApplicationModel> applications = this.applicationService.getApplicationsBy(2, a.getStudno(), null, null);
		System.out.println("Applications:      " + applications.size());
		for(ApplicationModel app : applications) {
			System.out.println("   " + app.getAppno() + "  offering " + app.getOfferno()
					+ "  submitted " + app.getSubmitdt() + "  " + app.getStatus().toDatabaseValue());
		}
		System.out.println();
	}

	//registration date: blank = today
	private LocalDate promptRegdate() {
		while(true) {
			System.out.print("Registration date (YYYY-MM-DD, blank = today): ");
			String input = sc.nextLine().trim();
			if(input.isEmpty()) {
				return null;	//the service reads null as today
			}
			try {
				return LocalDate.parse(input);
			}
			catch(java.time.format.DateTimeParseException e) {
				System.out.println("Dates must use the format YYYY-MM-DD");
			}
		}
	}

	public static void displayApplicants(ArrayList<ApplicantModel> applicants) {
		if(applicants.isEmpty()) {
			System.out.println("No applicants found.");
			return;
		}
		System.out.printf("%-12s %-24s %-9s %-11s %-32s %s%n",
				"Student no", "Full name", "College", "Registered", "Course", "Email");
		for(ApplicantModel a : applicants) {
			System.out.printf("%-12s %-24s %-9s %-11s %-32s %s%n", a.getStudno(), a.getFullname(),
					a.getCollcode(), a.getRegdate(), a.getCourse(), a.getEmail());
		}
	}
}
