package ui;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Scanner;

import enums.*;
import model.*;
import service.*;
import util.InputValidator;
import util.TerminalManager;

/**
 * Renewal-check workflow (Member 2), opened from Programs > Select Program.
 * Works inside the selected program: only that program's applications and checks are offered.
 * Collects input, calls RenewCheckService and shows results. All rules
 * (status, Renewal-only, thresholds, dates, stale edits) are enforced in the service.
 */
public class RenewalCheckMenu {

	private Scanner sc;
	private RenewCheckService renewCheckService;
	private ApplicationService applicationService;
	private ApplicantService applicantService;
	private ProgramModel program;	//the program selected in ProgramMenu

	public RenewalCheckMenu(Scanner sc, RenewCheckService renewCheckService,
			ApplicationService applicationService, ApplicantService applicantService) {
		this.sc = sc;
		this.renewCheckService = renewCheckService;
		this.applicationService = applicationService;
		this.applicantService = applicantService;
	}

	//opens the workspace for the selected program
	public void start(ProgramModel program) {
		if(program == null) {
			return;
		}
		if(program.getProgtype() != ProgramType.RENEWAL) {
			System.out.println("Renewal checks only apply to Renewal programs ("
					+ program.getProgcode() + " is " + program.getProgtype().toDatabaseValue() + ").");
			TerminalManager.pause(sc);
			return;
		}
		this.program = program;
		
		while(true) {
			this.manageRenewalsMenu();
			System.out.print("Enter choice: ");
			int choice = InputValidator.getValidInt(sc, 0, 4);

			switch(choice) {
				case 1: this.enterCheck();   break;
				case 2: this.searchChecks(); break;
				case 3: this.editCheck();    break;
				case 4: this.deleteCheck();  break;
				case 0: return;
				default:
					System.out.println("Invalid input.");
					TerminalManager.pause(sc);
			}
		}
	}

	public void manageRenewalsMenu() {
		TerminalManager.clearScreen();
		System.out.println("Manage Renewal Checks - " + this.program.getProgcode() + " " + this.program.getProgname());
		System.out.println("Requirements: at least " + this.program.getMinunits()
				+ " units, GPA no greater than " + this.program.getMaxgpa());
		System.out.println();
		System.out.println("[1] Enter Renewal Check");
		System.out.println("[2] Search Renewal Checks");
		System.out.println("[3] Edit Renewal Check");
		System.out.println("[4] Delete Renewal Check");
		System.out.println("[0] Return");
	}

	//---------------------------------------------------------------------------------
	// [1] Enter
	//---------------------------------------------------------------------------------

	private void enterCheck() {
		TerminalManager.clearScreen();
		System.out.println("=========== Enter Renewal Check ===========");
		this.listAwaitingApplications();
		ApplicationModel application = this.promptApplication();
		if(application == null) {
			return;
		}

		try {
			//early stops so the user doesn't type everything for nothing (the service checks these again)
			ProgramModel program = this.renewCheckService.getProgramOf(application);
			if(program.getProgtype() != ProgramType.RENEWAL) {
				System.out.println("Renewal checks only apply to Renewal programs.");
				TerminalManager.pause(sc);
				return;
			}
			if(this.renewCheckService.findByAppno(application.getAppno()) != null) {
				System.out.println("This application already has a renewal check. Use Edit Renewal Check instead.");
				TerminalManager.pause(sc);
				return;
			}
			if(application.getStatus() != ApplicationStatus.SUBMITTED) {
				System.out.println("Renewal checks can only be entered while the application is Submitted.");
				TerminalManager.pause(sc);
				return;
			}

			String awardref = this.promptText("Prior award reference: ", null);
			int units = this.promptUnits("Verified completed units: ", null);
			BigDecimal gpa = this.promptGpa("Verified GPA (1.00 - 5.00): ", null);
			LocalDate checkdt = this.promptDate("Check date (YYYY-MM-DD, blank = today): ", null, true);
			String checkby = this.promptText("Checked by (staff name): ", null);

			this.showThresholdHint(program, units, gpa);
			RenewalResult result = this.promptResult(null);
			String notes = this.promptNotes(result, null);

			String checkno = this.renewCheckService.createCheck(application.getAppno(), awardref, units,
					gpa, checkdt, checkby, result, notes);
			System.out.println("Renewal check " + checkno + " recorded (" + result.toDatabaseValue() + ").");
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

	private void searchChecks() {
		while(true) {
			TerminalManager.clearScreen();
			System.out.println("Search renewal checks of " + this.program.getProgcode() + " by:");
			System.out.println("[1] check reference (checkno)");
			System.out.println("[2] application (appno)");
			System.out.println("[3] student (student number or name)");
			System.out.println("[4] check date range");
			System.out.println("[5] result (Eligible / Ineligible)");
			System.out.println("[0] back");
			System.out.print("Enter choice: ");
			int mode = InputValidator.getValidInt(sc, 0, 5);

			if(mode == -1) {
				System.out.println("Invalid input.");
				TerminalManager.pause(sc);
				continue;
			}
			if(mode == 0) {
				return;
			}

			String identifier = null;
			String from = null;
			String to = null;
			if(mode == 4) {
				System.out.print("from (YYYY-MM-DD): ");
				from = sc.nextLine();
				System.out.print("to (YYYY-MM-DD): ");
				to = sc.nextLine();
			}
			else {
				System.out.print("Enter search value: ");
				identifier = sc.nextLine();
			}

			try {
				ArrayList<RenewCheckModel> checks = this.renewCheckService.getChecksBy(mode, identifier, from, to,
						this.program.getProgcode());
				System.out.println();
				System.out.println(checks.size() + " renewal check(s) found");
				displayChecks(checks);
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
	// [3] Edit (correction)
	//---------------------------------------------------------------------------------

	private void editCheck() {
		TerminalManager.clearScreen();
		System.out.println("=========== Edit Renewal Check ===========");
		this.listEditableChecks();
		ApplicationModel application = this.promptApplication();
		if(application == null) {
			return;
		}

		try {
			RenewCheckModel check = this.renewCheckService.findByAppno(application.getAppno());
			if(check == null) {
				System.out.println("This application has no renewal check. Use Enter Renewal Check instead.");
				TerminalManager.pause(sc);
				return;
			}

			//Evaluated: explicit authorization to clear the evaluation; final states are rejected by the service
			boolean correction = this.confirmCorrectionIfEvaluated(application);
			if(application.getStatus() == ApplicationStatus.EVALUATED && !correction) {
				return;
			}

			ProgramModel program = this.renewCheckService.getProgramOf(application);

			System.out.println("Press Enter to keep the current value.");
			String awardref = this.promptText("Prior award reference [" + check.getAwardref() + "]: ", check.getAwardref());
			int units = this.promptUnits("Verified completed units [" + check.getUnits() + "]: ", check.getUnits());
			BigDecimal gpa = this.promptGpa("Verified GPA [" + check.getGpa() + "]: ", check.getGpa());
			//blank keeps the saved date: a corrected typo doesn't move the actual verification date
			LocalDate checkdt = this.promptDate("Check date [" + check.getCheckdt() + "]: ", check.getCheckdt(), false);
			String checkby = this.promptText("Checked by [" + check.getCheckby() + "]: ", check.getCheckby());

			this.showThresholdHint(program, units, gpa);
			RenewalResult result = this.promptResult(check.getResult());
			String notes = this.promptNotes(result, check.getNotes());

			if(correction) {
				this.renewCheckService.editCheckWithCorrection(check, awardref, units, gpa,
						checkdt, checkby, result, notes);
				System.out.println("Renewal check updated. Evaluation cleared: application is back to Submitted.");
			}
			else {
				this.renewCheckService.editCheck(check, awardref, units, gpa, checkdt, checkby, result, notes);
				System.out.println("Renewal check updated.");
			}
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

	private void deleteCheck() {
		TerminalManager.clearScreen();
		System.out.println("=========== Delete Renewal Check ===========");
		this.listEditableChecks();
		ApplicationModel application = this.promptApplication();
		if(application == null) {
			return;
		}

		try {
			RenewCheckModel check = this.renewCheckService.findByAppno(application.getAppno());
			if(check == null) {
				System.out.println("This application has no renewal check.");
				TerminalManager.pause(sc);
				return;
			}

			System.out.println("Delete renewal check " + check.getCheckno() + " of " + check.getAppno()
					+ "? Only erroneous checks should be deleted.");
			System.out.print("Type Y to confirm: ");
			if(!sc.nextLine().trim().equalsIgnoreCase("Y")) {
				System.out.println("Cancelled.");
				TerminalManager.pause(sc);
				return;
			}

			this.renewCheckService.deleteCheck(check);
			System.out.println("Renewal check deleted.");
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
	// Shared helpers
	//---------------------------------------------------------------------------------

	//asks for an appno, loads it and prints its context; null when going back or not found
	private ApplicationModel promptApplication() {
		System.out.print("Enter appno (0 to go back): ");
		String appno = sc.nextLine().trim();
		if(appno.equals("0")) {
			return null;
		}

		try {
			ApplicationModel application = this.applicationService.findByAppno(appno);
			if(application == null) {
				System.out.println("No application found!");
				TerminalManager.pause(sc);
				return null;
			}
			String appProgcode = this.renewCheckService.getProgramOf(application).getProgcode();
			if(!appProgcode.equals(this.program.getProgcode())) {
				System.out.println("Application " + application.getAppno() + " is under program " + appProgcode
						+ ", not " + this.program.getProgcode() + ".");
				TerminalManager.pause(sc);
				return null;
			}
			this.showContext(application);
			return application;
		}
		catch(IllegalArgumentException | IllegalStateException e) {
			System.out.println(e.getMessage());
		}
		catch(SQLException e) {
			System.out.println("Database error " + e.getMessage());
		}
		TerminalManager.pause(sc);
		return null;
	}

	//Submitted applications of this program that still need a check
	private void listAwaitingApplications() {
		try {
			ArrayList<ApplicationModel> awaiting =
					this.renewCheckService.getApplicationsAwaitingCheck(this.program.getProgcode());
			if(awaiting.isEmpty()) {
				System.out.println("No Submitted applications under " + this.program.getProgcode()
						+ " are waiting for a renewal check.");
			}
			else {
				System.out.println("Submitted applications under " + this.program.getProgcode()
						+ " without a renewal check:");
				for(ApplicationModel a : awaiting) {
					System.out.println("   " + a.getAppno() + "  student " + a.getStudno()
							+ "  offering " + a.getOfferno() + "  submitted " + a.getSubmitdt());
				}
			}
		}
		catch(SQLException e) {
			System.out.println("Database error " + e.getMessage());
		}
		System.out.println();
	}
	
	//checks of this program whose application is still Submitted or Evaluated
	private void listEditableChecks() {
		try {
			ArrayList<RenewCheckModel> checks =
					this.renewCheckService.getEditableChecks(this.program.getProgcode());
			System.out.println("Renewal checks under " + this.program.getProgcode()
					+ " that can still be changed (application Submitted or Evaluated):");
			displayChecks(checks);
		}
		catch(SQLException e) {
			System.out.println("Database error " + e.getMessage());
		}
		System.out.println();
	}

	//applicant, offering, program requirements, and any existing check (spec: renewal-check entry display)
	private void showContext(ApplicationModel application) throws SQLException {
		ApplicantModel applicant = this.applicantService.findByStudno(application.getStudno());
		ProgramModel program = this.renewCheckService.getProgramOf(application);
		RenewCheckModel check = this.renewCheckService.findByAppno(application.getAppno());

		System.out.println();
		System.out.println("Application: " + application.getAppno()
				+ " | status " + application.getStatus().toDatabaseValue()
				+ " | submitted " + application.getSubmitdt());
		System.out.println("Applicant:   " + application.getStudno()
				+ (applicant == null ? "" : " - " + applicant.getFullname()));
		System.out.println("Offering:    " + application.getOfferno());
		System.out.println("Program:     " + program.getProgcode() + " - " + program.getProgname()
				+ " (" + program.getProgtype().toDatabaseValue() + ")");
		if(program.getProgtype() == ProgramType.RENEWAL) {
			System.out.println("Requirements: at least " + program.getMinunits()
					+ " units, GPA no greater than " + program.getMaxgpa());
		}
		if(check == null) {
			System.out.println("Renewal check: none");
		}
		else {
			System.out.println("Renewal check:");
			ArrayList<RenewCheckModel> one = new ArrayList<>();
			one.add(check);
			displayChecks(one);
		}
		System.out.println();
	}

	//hint only: staff still choose the result, because an invalid prior award makes a student
	//Ineligible even when the numbers pass
	private void showThresholdHint(ProgramModel program, int units, BigDecimal gpa) {
		if(program.getMinunits() == null || program.getMaxgpa() == null) {
			return;
		}
		boolean passes = units >= program.getMinunits() && gpa.compareTo(program.getMaxgpa()) <= 0;
		System.out.println("Thresholds: min " + program.getMinunits() + " units, max GPA " + program.getMaxgpa()
				+ " -> numbers " + (passes ? "PASS" : "FAIL (only Ineligible can be saved)"));
	}

	private boolean confirmCorrectionIfEvaluated(ApplicationModel application) {
		if(application.getStatus() != ApplicationStatus.EVALUATED) {
			return false;
		}
		System.out.println("This application is Evaluated (score " + application.getScore()
				+ " by " + application.getEvalby() + " on " + application.getEvaldate() + ").");
		System.out.println("Changing its renewal check CLEARS that evaluation and returns the application to Submitted.");
		System.out.print("Type Y to authorize the correction: ");
		if(sc.nextLine().trim().equalsIgnoreCase("Y")) {
			return true;
		}
		System.out.println("Cancelled.");
		TerminalManager.pause(sc);
		return false;
	}

	/*
	 * Prompt helpers. Each one re-asks until the input can be read, so callers never get an
	 * "invalid" value back. Blank input returns `keep` (the current value when editing).
	 * Range/business rules are left to the service.
	 */

	private String promptText(String prompt, String keep) {
		while(true) {
			System.out.print(prompt);
			String input = sc.nextLine().trim();
			if(!input.isEmpty()) {
				return input;
			}
			if(keep != null) {
				return keep;
			}
			System.out.println("This field is required.");
		}
	}

	private int promptUnits(String prompt, Integer keep) {
		while(true) {
			System.out.print(prompt);
			String input = sc.nextLine().trim();
			if(input.isEmpty() && keep != null) {
				return keep;
			}
			try {
				return Integer.parseInt(input);
			}
			catch(NumberFormatException e) {
				System.out.println("Units must be a whole number.");
			}
		}
	}

	private BigDecimal promptGpa(String prompt, BigDecimal keep) {
		while(true) {
			System.out.print(prompt);
			String input = sc.nextLine().trim();
			if(input.isEmpty() && keep != null) {
				return keep;
			}
			try {
				return new BigDecimal(input);
			}
			catch(NumberFormatException e) {
				System.out.println("GPA must be a number, e.g. 2.25");
			}
		}
	}

	//blank returns `keep`; when creating, keep is null and the service reads null as "today"
	private LocalDate promptDate(String prompt, LocalDate keep, boolean blankAllowed) {
		while(true) {
			System.out.print(prompt);
			String input = sc.nextLine().trim();
			if(input.isEmpty() && (blankAllowed || keep != null)) {
				return keep;
			}
			try {
				return LocalDate.parse(input);
			}
			catch(DateTimeParseException e) {
				System.out.println("Dates must use the format YYYY-MM-DD");
			}
		}
	}

	private RenewalResult promptResult(RenewalResult keep) {
		while(true) {
			System.out.println("Result: [1] Eligible  [2] Ineligible"
					+ (keep == null ? "" : "  (Enter = keep " + keep.toDatabaseValue() + ")"));
			System.out.print("Enter choice: ");
			String input = sc.nextLine().trim();
			if(input.isEmpty() && keep != null) {
				return keep;
			}
			if(input.equals("1")) {
				return RenewalResult.ELIGIBLE;
			}
			if(input.equals("2")) {
				return RenewalResult.INELIGIBLE;
			}
			System.out.println("Choose 1 or 2.");
		}
	}

	//notes: Enter keeps the current notes, "-" clears them
	private String promptNotes(RenewalResult result, String keep) {
		String label = (result == RenewalResult.INELIGIBLE)
				? "Reason for Ineligible (required)"
				: "Notes (optional)";
		if(keep != null) {
			label += " [" + keep + "] (Enter = keep, - = clear)";
		}
		System.out.print(label + ": ");
		String input = sc.nextLine().trim();
		if(input.isEmpty()) {
			return keep;
		}
		if(input.equals("-")) {
			return null;
		}
		return input;
	}

	public static void displayChecks(ArrayList<RenewCheckModel> checks) {
		if(checks.isEmpty()) {
			System.out.println("No renewal checks found.");
			return;
		}
		System.out.printf("%-11s %-11s %-26s %5s %5s %-10s %-11s %-18s %s%n",
				"Check no", "Appno", "Award ref", "Units", "GPA", "Date", "Result", "Checked by", "Notes");
		for(RenewCheckModel c : checks) {
			System.out.printf("%-11s %-11s %-26s %5d %5s %-10s %-11s %-18s %s%n",
					c.getCheckno(), c.getAppno(), c.getAwardref(), c.getUnits(), c.getGpa(),
					c.getCheckdt(), c.getResult().toDatabaseValue(), c.getCheckby(),
					c.getNotes() == null ? "" : c.getNotes());
		}
	}
}
