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
import dao.ReportDAO.DocumentVerificationRow;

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
					documentVerificationReport();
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
	
	/*=========================================
	                 REPORT 1
	=========================================*/	
	
	private void applicantParticipationReport() {
		int minimum;
		
		TerminalManager.clearScreen();

		System.out.println("Applicant Submission Participation");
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
			System.out.print("Student number (blank = All): ");
			String studentNumber = sc.nextLine().trim();

			System.out.print("Applicant name (blank = All): ");
			String name = sc.nextLine().trim();

			System.out.print("College code (blank = All): ");
			String collegeCode = sc.nextLine().trim();

			System.out.print("Minimum application count (blank = 0): ");
			String minimumInput = sc.nextLine().trim();

			minimum = 0;

			if (!minimumInput.isEmpty()) {
				minimum = Integer.parseInt(minimumInput);
			}

			ArrayList<ApplicantParticipationRow> rows =
				reportService.getApplicantSubmissionParticipation(
					start, end, studentNumber, name, collegeCode, minimum);

			System.out.println();
			System.out.println("Member 1 | Applicant Submission Participation");
			System.out.println("Date basis: Application Submission Date");
			System.out.println("Period: " + start + " to " + end);
			System.out.println("Student: " + (studentNumber.isEmpty() ? "All" : studentNumber));
			System.out.println("Name: " + (name.isEmpty() ? "All" : name));
			System.out.println("College: " + (collegeCode.isEmpty() ? "All" : collegeCode));
			System.out.println("Minimum applications: " + minimum);
			System.out.println();

			if (rows.isEmpty()) {
				System.out.println("No qualifying applicants found.");
			} else {
				System.out.printf("%-14s %-30s %-8s %12s %12s%n",
					"Student Number", "Full Name", "College",
					"Applications", "Programs");

				System.out.println("--------------------------------------------------------------------------------");

				for (ApplicantParticipationRow row : rows) {
					System.out.printf("%-14s %-30s %-8s %12d %12d%n",
						row.studno(),
						row.fullname(),
						row.collcode(),
						row.totalSubmissions(),
						row.distinctPrograms());
				}

				System.out.println("--------------------------------------------------------------------------------");
				System.out.println("Total applicants: " + rows.size());
			}

		} catch (SQLException | IllegalArgumentException | DateTimeException e) {
			System.out.println("Error generating a report: " + e.getMessage());
		}

		TerminalManager.pause(sc);
	}
	
	/*=========================================
	                 REPORT 2
	=========================================*/	


private void applicationsReceivedByOfferingReport() {
    TerminalManager.clearScreen();

    System.out.println("Applications Received by Offering");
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
        System.out.print("Offering reference (blank = All): ");
        String offeringRef = sc.nextLine().trim();

        System.out.print("Program code (blank = All): ");
        String programCode = sc.nextLine().trim();

        System.out.print("Program model (All/FirstAward/Renewal, blank = All): ");
        String model = sc.nextLine().trim();

        System.out.print("Minimum application count (blank = 0): ");
        String minimumInput = sc.nextLine().trim();

        if (model.isEmpty()) {
            model = "All";
        }

        int minimum = 0;

        if (!minimumInput.isEmpty()) {
            minimum = Integer.parseInt(minimumInput);
        }

        ArrayList<OfferingApplicationsRow> rows =
            reportService.getApplicationsReceivedByOffering(
                start, end, offeringRef, programCode, model, minimum);

        System.out.println();
        System.out.println("Member 2 | Applications Received by Offering");
        System.out.println("Date basis: Application Submission Date");
        System.out.println("Period: " + start + " to " + end);
        System.out.println("Offering: " + (offeringRef.isEmpty() ? "All" : offeringRef));
        System.out.println("Program: " + (programCode.isEmpty() ? "All" : programCode));
        System.out.println("Model: " + model);
        System.out.println("Minimum applications: " + minimum);
        System.out.println();

        if (rows.isEmpty()) {
            System.out.println("No qualifying offerings found.");
        } else {
            System.out.printf(
                "%-12s %-45s %-10s %-12s %12s %12s %12s%n",
                "Offering", "Title", "Program", "Model",
                "Applications", "Earliest", "Latest");

            System.out.println("-----------------------------------------------------------------------------------------------------------------------------");

            for (OfferingApplicationsRow row : rows) {
                System.out.printf(
                    "%-12s %-45.45s %-10s %-12s %12d %12s %12s%n",
                    row.offerno(),
                    row.title(),
                    row.progcode(),
                    row.progtype().equals("FirstAward") ? "First Award": row.progtype(),
                    row.totalApplications(),
                    row.earliestSubmission() == null ? "-" : row.earliestSubmission(),
                    row.latestSubmission() == null ? "-" : row.latestSubmission()
                );
            }

            System.out.println("-----------------------------------------------------------------------------------------------------------------------------");
            System.out.println("Total offerings: " + rows.size());
        }

    } catch (SQLException | IllegalArgumentException | DateTimeException e) {
        System.out.println("Error generating a report: " + e.getMessage());
    }

    TerminalManager.pause(sc);
}

	
	/*=========================================
	                 REPORT 3
	=========================================*/	
	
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
			System.out.println("Member 3 | Application Evaluation Summary");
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
	
	/*=========================================
	                 REPORT 4
	=========================================*/	
    private void documentVerificationReport() {
        TerminalManager.clearScreen();

        System.out.println("Document Submissions by Verification Result");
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
            System.out.print("Document category (All/Identity/Grades/Income/Enrollment, blank = All): ");
            String category = sc.nextLine().trim();

            System.out.print("Verification result (All/Pending/Accepted/Rejected, blank = All): ");
            String result = sc.nextLine().trim();

            System.out.print("Application reference (blank = All): ");
            String applicationRef = sc.nextLine().trim();

            System.out.print("Minimum document count (blank = 0): ");
            String minimumInput = sc.nextLine().trim();

            if (category.isEmpty()) {
                category = "All";
            }

            if (result.isEmpty()) {
                result = "All";
            }

            int minimum = 0;

            if (!minimumInput.isEmpty()) {
                minimum = Integer.parseInt(minimumInput);
            }

            ArrayList<DocumentVerificationRow> rows =
                reportService.getDocumentSubmissionsByVerificationResult(
                    start, end, category, result, applicationRef, minimum);

            System.out.println();
            System.out.println("Member 4 | Document Submissions by Verification Result");
            System.out.println("Date basis: Document Receipt Date");
            System.out.println("Period: " + start + " to " + end);
            System.out.println("Category: " + category);
            System.out.println("Result: " + result);
            System.out.println("Application: " + (applicationRef.isEmpty() ? "All" : applicationRef));
            System.out.println("Minimum document count: " + minimum);
            System.out.println();

            if (rows.isEmpty()) {
                System.out.println("No qualifying document records found.");
            } else {
                System.out.printf(
                    "%-12s %-10s %10s %13s %11s %14s %14s%n",
                    "Category", "Result", "Documents",
                    "Applications", "Applicants", "Earliest", "Latest");

                System.out.println(
                    "---------------------------------------------------------------------------------------------------");

                for (DocumentVerificationRow row : rows) {
                    System.out.printf(
                        "%-12s %-10s %10d %13d %11d %14s %14s%n",
                        row.doctype(),
                        row.result(),
                        row.documentCount(),
                        row.applicationCount(),
                        row.applicantCount(),
                        row.earliestReceipt(),
                        row.latestReceipt()
                    );
                }

                System.out.println(
                    "---------------------------------------------------------------------------------------------------");
                System.out.println("Total groups: " + rows.size());
            }

        } catch (SQLException | IllegalArgumentException | DateTimeException e) {
            System.out.println("Error generating a report: " + e.getMessage());
        }

        TerminalManager.pause(sc);
    }
}	
