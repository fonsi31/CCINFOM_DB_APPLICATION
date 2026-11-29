package ui;

import java.util.Scanner;
import java.util.ArrayList;
import java.sql.SQLException;
import util.InputValidator;
import util.TerminalManager;
import service.ReportService;
import java.time.LocalDate;
import java.time.DateTimeException;
import dao.ReportDAO.ApplicantParticipationRow;
import dao.ReportDAO.OfferingApplicationsRow;
import dao.ReportDAO.EvaluationSummaryRow;

public class ReportsMenu {
	
	private Scanner sc;
	private ReportService reportService;

	public ReportsMenu(Scanner sc, ReportService reportService) {
		this.sc = sc;
		this.reportService = reportService;
	}
	
	public void run() {
		
		int choice = 0;
		
		menuLoop:
		while (true) {
			TerminalManager.clearScreen();
			System.out.println("[1] Applicant Submission Participation");
			System.out.println("[2] Applications Received by Offering");
			System.out.println("[3] Application Evaluation Summary");
			System.out.println("[4] Document Submissions by Verification Result");
			System.out.println("[5] Back");
			System.out.print("Choice: ");
			choice = InputValidator.getValidInt(sc, 1, 5);
			
			switch(choice) {
				case 1:
					applicantParticipationReport();
					break;
					
				case 2:
					applicationsReceivedByOfferingReport();
					break;
					
				case 3:
					applicationEvaluationSummaryReport();
					break;
					
				case 4:
					break;
					
				case 5:
					break menuLoop;
				
				default:
					System.out.println("Invalid Input!");
					TerminalManager.pause(sc);
					break;
			}
		}
	}
	
	private void applicantParticipationReport(){
		int year = -1;

		TerminalManager.clearScreen();

		System.out.println("Applicant Participation Report");
		System.out.println("========================================");
		System.out.print("Enter reporting year: ");
		year = InputValidator.getValidInt(sc, 1900, 9998);

		if (year == -1){
			System.out.println("Invalid year!");
			return;
		}

		try {
			ArrayList<ApplicantParticipationRow> rows = reportService.getApplicantSubmissionParticipation(year);

			if (rows.isEmpty()) {
				System.out.println("There is no applicant participation.");
			} else {
				System.out.printf("%-14s %-30s %12s%n", "Student Number", "Full Name", "Submissions");
				System.out.println("--------------------------------------------------------------");

				for (ApplicantParticipationRow row : rows){
					System.out.printf("%-14s %-30s %12d%n", row.studno(), row.fullname(), row.totalSubmissions());
				}

				System.out.println("--------------------------------------------------------------");
				System.out.println("Total applicants: " + rows.size());
			}

		} catch (SQLException | IllegalArgumentException e) {
			System.out.println("Error generating a report: " + e.getMessage());
		}

		TerminalManager.pause(sc);
	}
	

	private void applicationsReceivedByOfferingReport() {
		int year = -1;

		TerminalManager.clearScreen();

		System.out.println("Applications Received by Offering");
		System.out.println("========================================");
		System.out.print("Enter reporting year: ");
		year = InputValidator.getValidInt(sc, 1900, 9998);

		if (year == -1) {
			System.out.println("Invalid year!");
			TerminalManager.pause(sc);
			return;
		}

		try {
			ArrayList<OfferingApplicationsRow> rows = reportService.getApplicationsReceivedByOffering(year);

			if (rows.isEmpty()) {
				System.out.println("There are no offerings.");
			} else {
				System.out.printf("%-14s %-50s %12s%n", "Offering No.", "Title", "Applications");
				System.out.println("------------------------------------------------------------------------------");

				for (OfferingApplicationsRow row : rows) {
					System.out.printf("%-14s %-50s %12d%n",
						row.offerno(),
						row.title(),
						row.totalApplications());
				}

				System.out.println("------------------------------------------------------------------------------");
				System.out.println("Total offerings: " + rows.size());
			}

		} catch (SQLException | IllegalArgumentException e) {
			System.out.println("Error generating a report: " + e.getMessage());
		}

		TerminalManager.pause(sc);
	}
	
	// summarizes saved evaluations, dated within the inclusive (optional) user-selected bounds.
	// optional filters are added, and several applications evaluated by one student across multiple offers
	// increases evaluation count, but only counts the student once
	private void applicationEvaluationSummaryReport() {
		int minimum;
		
		TerminalManager.clearScreen();

		System.out.println("Application Evaluation Summary");
		System.out.println("========================================");

		try {
			
			//custom reporting period input, default to 2025-01-01, and 2025-12-31 as start date end date if blank
			System.out.print("Start date (YYYY-MM-DD, blank = 2025-01-01): ");
			String startInput = sc.nextLine().trim();

			System.out.print("End date (YYYY-MM-DD, blank = 2025-12-31): ");
			String endInput = sc.nextLine().trim();

			if (startInput.isEmpty()) {
				startInput = "2025-01-01";
			}

			if (endInput.isEmpty()) {
				endInput = "2025-12-31";
			}

			LocalDate start = LocalDate.parse(startInput);
			LocalDate end = LocalDate.parse(endInput);

			// optional filters, allows the user to leave these fields blank
			System.out.print("Program code (blank = All): ");
			String programCode = sc.nextLine().trim();

			System.out.print("Program model (All/FirstAward/Renewal, blank = All): ");
			String model = sc.nextLine().trim();

			System.out.print("Application status (All/Submitted/Evaluated/Approved/Rejected/Withdrawn, blank = All): ");
			String status = sc.nextLine().trim();

			System.out.print("Minimum evaluated applications (blank = 0): ");
			String minimumInput = sc.nextLine().trim();

			if (model.isEmpty()) {
				model = "All";
			}

			if (status.isEmpty()) {
				status = "All";
			}

			minimum = 0;

			if (!minimumInput.isEmpty()) {
				minimum = Integer.parseInt(minimumInput);
			}

			ArrayList<EvaluationSummaryRow> rows =
				reportService.getApplicationEvaluationSummary(
					start, end, programCode, model, status, minimum);

			System.out.println();
			System.out.println("Application Evaluation Summary");
			System.out.println("Date basis: Evaluation Date");
			System.out.println("Period: " + start + " to " + end);
			System.out.println("Program: " + (programCode.isEmpty() ? "All" : programCode));
			System.out.println("Model: " + model);
			System.out.println("Status: " + status);
			System.out.println("Minimum evaluated applications: " + minimum);
			System.out.println();

			if (rows.isEmpty()) {
				System.out.println("No qualifying evaluations found.");
			} else {
				System.out.printf(
					"%-10s %-48s %-12s %10s %10s %10s %10s %10s%n",
					"Program", "Name", "Status", "Evaluated",
					"Applicants", "Average", "Minimum", "Maximum");

				System.out.println("----------------------------------------------------------------------------------------------------------------------------");

				for (EvaluationSummaryRow row : rows) {
					System.out.printf(
						"%-10s %-48s %-12s %10d %10d %10.2f %10.2f %10.2f%n",
						row.progcode(),
						row.progname(),
						row.status(),
						row.evaluatedCount(),
						row.applicantCount(),
						row.averageScore(),
						row.minimumScore(),
						row.maximumScore()
					);
				}

				System.out.println("----------------------------------------------------------------------------------------------------------------------------");
				System.out.println("Total groups: " + rows.size());
			}

		} catch (SQLException | IllegalArgumentException | DateTimeException e) {
			System.out.println("Error generating a report: " + e.getMessage());
		}

		TerminalManager.pause(sc);
	}
}	
