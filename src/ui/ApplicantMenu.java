package ui;

import java.util.InputMismatchException;
import java.util.Scanner;
import util.TerminalManager;
import service.ApplicantService;
import java.sql.SQLException;
import java.util.ArrayList;
import model.ApplicantModel;
import util.InputValidator;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

public class ApplicantMenu { 
	private Scanner sc;
	private ApplicantService applicantService;

	public ApplicantMenu(Scanner sc, ApplicantService applicantService){
		this.sc = sc;
		this.applicantService = applicantService;
	}
	public void start() {
        boolean running = true;
		int choice = -1;

        while (running) {
            manageApplicantsMenu();
			choice = -1;
            System.out.print("Enter choice: ");

			try {
				choice = sc.nextInt();
				sc.nextLine();
			} catch (InputMismatchException e){
				sc.nextLine();
				choice = -1;
			}
			
			if (choice == 1){
				registerApplicant();
			} else if (choice == 2){
				searchApplicants();
			} else if (choice == 3){
				editApplicant();						
			} else if (choice == 4){
				deleteApplicant();
			} else if (choice == 0){
				System.out.println("Exiting...");
				running = false;
			} else {
				System.out.println("Invalid input.");
			}
            System.out.println();
		}
	}
	
	public void manageApplicantsMenu(){
			TerminalManager.clearScreen();
            System.out.println("Manage Applicants: ");
            System.out.println("[1] Register Applicant");
            System.out.println("[2] Search Applicants");
            System.out.println("[3] Edit Applicant");
            System.out.println("[4] Delete Applicant");
            System.out.println("[0] Back to Main Menu");	
	}
	
	private void searchApplicants() {
		int mode  = 0;
		
		TerminalManager.clearScreen();

		System.out.println("=========================================");
		System.out.println("            SEARCH APPLICANTS            ");
		System.out.println("=========================================");

		System.out.println("[1] Student Number");
		System.out.println("[2] Full Name");
		System.out.println("[3] Email");
		System.out.println("[4] Mobile Number");
		System.out.println("[5] College");
		System.out.println("[6] Course");
		System.out.println("[0] Back");

		System.out.print("Search by: ");
		mode = InputValidator.getValidInt(sc, 0, 6);

		if (mode == 0) {
			return;
		}

		if (mode == -1) {
			System.out.println("Invalid search option.");
			TerminalManager.pause(sc);
			return;
		}

		System.out.print("Enter search: ");
		String identifier = sc.nextLine().trim();

		try {
			ArrayList<ApplicantModel> applicants =
					applicantService.getApplicantsBy(mode, identifier);

			if (applicants.isEmpty()) {
				System.out.println("No matching applicants found.");
			}
		else {
			System.out.println("\nMatching Applicants:");

			System.out.printf("%-15s %-30s %-10s%n",
					"Student Number", "Full Name", "College");

			for (ApplicantModel applicant : applicants) {
				System.out.printf("%-15s %-30.30s %-10s%n",
						applicant.getStudno(),
						applicant.getFullname(),
						applicant.getCollcode());
			}

			System.out.println("\nTotal matches: " + applicants.size());

			System.out.print("\nEnter student number to select (0 to go back): ");
			String studno = sc.nextLine().trim();

			if (!studno.equals("0")) {
				ApplicantModel selected = null;

				for (ApplicantModel applicant : applicants) {
					if (applicant.getStudno().equals(studno)) {
						selected = applicant;
						break;
					}
				}

				if (selected == null) {
					System.out.println("Applicant not found in search results.");
				}
				else {
					System.out.println("\n========== APPLICANT PROFILE ==========");
					System.out.println("Student Number: " + selected.getStudno());
					System.out.println("Full Name: " + selected.getFullname());
					System.out.println("Email: " + selected.getEmail());
					System.out.println("Mobile: " +
							(selected.getMobile() == null ? "-" : selected.getMobile()));
					System.out.println("Registration Date: " + selected.getRegdate());
					System.out.println("College Code: " + selected.getCollcode());
					System.out.println("Course: " + selected.getCourse());
					System.out.println("Revision: " + selected.getRevno());
					}
				}
			}
		}
		catch (IllegalArgumentException e) {
			System.out.println(e.getMessage());
		}
		catch (SQLException e) {
			System.out.println("Database error: " + e.getMessage());
		}

		TerminalManager.pause(sc);
	}
	
	public static void displayApplicants() {
		//use service to retrieve applicants
	}
	
	private void registerApplicant() {
		TerminalManager.clearScreen();

		System.out.println("=========================================");
		System.out.println("           REGISTER APPLICANT            ");
		System.out.println("=========================================");

		System.out.print("Student Number: ");
		String studno = sc.nextLine().trim();

		System.out.print("Full Name: ");
		String fullname = sc.nextLine().trim();

		System.out.print("Email: ");
		String email = sc.nextLine().trim();

		System.out.print("Mobile Number (optional): ");
		String mobile = sc.nextLine().trim();

		System.out.print("Registration Date (YYYY-MM-DD): ");
		String dateInput = sc.nextLine().trim();

		System.out.print("College Code: ");
		String collcode = sc.nextLine().trim();

		System.out.print("Course: ");
		String course = sc.nextLine().trim();

		try {
			LocalDate regdate = LocalDate.parse(dateInput);

			boolean success = applicantService.registerApplicant(
					studno, fullname, email, mobile,
					regdate, collcode, course
			);

			if (success) {
				System.out.println("\nApplicant registered successfully!");
				System.out.println("Student Number: " + studno);
			}
			else {
				System.out.println("\nApplicant registration failed.");
			}
		}
		catch (DateTimeParseException e) {
			System.out.println("Invalid date format. Use YYYY-MM-DD.");
		}
		catch (IllegalArgumentException e) {
			System.out.println(e.getMessage());
		}
		catch (SQLException e) {
			System.out.println("Database error: " + e.getMessage());
		}

		TerminalManager.pause(sc);
	}	
	

	private void editApplicant() {
		TerminalManager.clearScreen();

		System.out.println("=========================================");
		System.out.println("             EDIT APPLICANT              ");
		System.out.println("=========================================");

		System.out.print("Enter Student Number (0 to cancel): ");
		String studno = sc.nextLine().trim();

		if (studno.equals("0")) {
			return;
		}

		try {
			ApplicantModel current = applicantService.findByStudno(studno);

			if (current == null) {
				System.out.println("Applicant not found.");
			}
			else {
				System.out.println("\nApplicant: " + current.getFullname());
				System.out.println("Student Number: " + current.getStudno());
				System.out.println("Current Revision: " + current.getRevno());

				System.out.println("\nLeave blank to keep the existing value.");

				System.out.print("Full Name [" + current.getFullname() + "]: ");
				String fullname = sc.nextLine().trim();

				if (fullname.isEmpty()) {
					fullname = current.getFullname();
				}

				System.out.print("Email [" + current.getEmail() + "]: ");
				String email = sc.nextLine().trim();

				if (email.isEmpty()) {
					email = current.getEmail();
				}

				String oldMobile = current.getMobile();

				if (oldMobile == null) {
					oldMobile = "None";
				}

				System.out.print("Mobile [" + oldMobile + "] (- to clear): ");
				String mobile = sc.nextLine().trim();

				if (mobile.isEmpty()) {
					mobile = current.getMobile();
				}
				else if (mobile.equals("-")) {
					mobile = null;
				}

				System.out.print("Registration Date [" + current.getRegdate() + "]: ");
				String dateInput = sc.nextLine().trim();

				LocalDate regdate = current.getRegdate();

				if (!dateInput.isEmpty()) {
					regdate = LocalDate.parse(dateInput);
				}

				System.out.print("College Code [" + current.getCollcode() + "]: ");
				String collcode = sc.nextLine().trim();

				if (collcode.isEmpty()) {
					collcode = current.getCollcode();
				}

				System.out.print("Course [" + current.getCourse() + "]: ");
				String course = sc.nextLine().trim();

				if (course.isEmpty()) {
					course = current.getCourse();
				}

				System.out.print("\nSave changes? (Y/N): ");
				String confirmation = sc.nextLine().trim();

				if (confirmation.equalsIgnoreCase("Y")) {
					boolean success = applicantService.editApplicant(
							current, fullname, email, mobile,
							regdate, collcode, course
					);

					if (success) {
						System.out.println("\nApplicant updated successfully!");
					}
					else {
						System.out.println("\nApplicant update failed.");
					}
				}
				else {
					System.out.println("\nEdit cancelled.");
				}
			}
		}
		catch (DateTimeParseException e) {
			System.out.println("Invalid date format. Use YYYY-MM-DD.");
		}
		catch (IllegalArgumentException | IllegalStateException e) {
			System.out.println(e.getMessage());
		}
		catch (SQLException e) {
			System.out.println("Database error: " + e.getMessage());
		}

		TerminalManager.pause(sc);
	}
	

private void deleteApplicant() {
    TerminalManager.clearScreen();

    System.out.println("=========================================");
    System.out.println("            DELETE APPLICANT             ");
    System.out.println("=========================================");

    System.out.print("Enter Student Number (0 to cancel): ");
    String studno = sc.nextLine().trim();

    if (studno.equals("0")) {
        return;
    }

    try {
        ApplicantModel current = applicantService.findByStudno(studno);

        if (current == null) {
            System.out.println("Applicant not found.");
        }
        else {
            System.out.println("\nApplicant Information:");

            System.out.println("Student Number: " + current.getStudno());
            System.out.println("Full Name: " + current.getFullname());
            System.out.println("Email: " + current.getEmail());
            System.out.println("College: " + current.getCollcode());
            System.out.println("Course: " + current.getCourse());

            System.out.print("\nAre you sure you want to delete this applicant? (Y/N): ");
            String confirmation = sc.nextLine().trim();

            if (confirmation.equalsIgnoreCase("Y")) {
                boolean success = applicantService.deleteApplicant(current);

                if (success) {
                    System.out.println("\nApplicant deleted successfully!");
                }
                else {
                    System.out.println("\nUnable to delete applicant.");
                    System.out.println("Applicant may have existing applications or an outdated revision.");
                }
            }
            else {
                System.out.println("\nDeletion cancelled.");
            }
        }
    }
    catch (SQLException e) {
        System.out.println("Database error: " + e.getMessage());
    }

    TerminalManager.pause(sc);
}

	
	
}