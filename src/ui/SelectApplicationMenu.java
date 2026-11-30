package ui;

import service.*;
import util.*;
import model.*;
import enums.ApplicationStatus;
import java.math.BigDecimal;
import java.util.Scanner;
import java.sql.*;

/**
 * Loads one application and runs the actions that change its state:
 * evaluate, record a decision, reopen an evaluation, and delete.
 * All business rules are checked by ApplicationService; this class only
 * collects input, calls the service and shows the result.
 */
public class SelectApplicationMenu {

	private ApplicationService applicationService;
	private Scanner sc;

	public SelectApplicationMenu(ApplicationService applicationService, Scanner sc) {
		this.applicationService = applicationService;
		this.sc = sc;
	}

	//[5] Display Applications
	public void displayAll() {
		TerminalManager.clearScreen();
		try {
			ApplicationMenu.displayApplications(this.applicationService.getAllApplications());
		}
		catch(SQLException e) {
			System.out.println("Database error " + e.getMessage());
		}
		System.out.println();
		TerminalManager.pause(sc);
	}

	//[6] Select Application: show details, then the actions
	public void run() {
		while(true) {
			TerminalManager.clearScreen();
			ApplicationModel application = this.promptAndLoad("select");
			if(application == null) {
				break;
			}
			this.actionLoop(application);
		}
	}

	//[4] Delete Application
	public void runDelete() {
		while(true) {
			TerminalManager.clearScreen();
			ApplicationModel application = this.promptAndLoad("delete");
			if(application == null) {
				break;
			}
			this.showDetails(application);
			this.delete(application);
		}
	}

	//asks for an appno and loads it; returns null when the user goes back
	private ApplicationModel promptAndLoad(String action) {
		while(true) {
			System.out.print("Enter appno of the application to " + action + " (0 to go back): ");
			String appno = this.sc.nextLine().trim();

			if(appno.equals("0")) {
				return null;
			}

			try {
				ApplicationModel application = this.applicationService.findByAppno(appno);
				if(application != null) {
					return application;
				}
				System.out.println("No application found!");
			}
			catch(SQLException e) {
				System.out.println("Database error " + e.getMessage());
			}
			TerminalManager.pause(sc);
			TerminalManager.clearScreen();
		}
	}

	private void actionLoop(ApplicationModel application) {
		while(true) {
			TerminalManager.clearScreen();
			this.showDetails(application);
			System.out.println();
			System.out.println("[1] Evaluate              (Submitted only)");
			System.out.println("[2] Record decision       (Approve / Reject / Withdraw)");
			System.out.println("[3] Reopen evaluation     (Evaluated only)");
			System.out.println("[4] Delete                (Submitted only)");
			System.out.println("[5] Back");
			System.out.print("Enter choice: ");
			int choice = InputValidator.getValidInt(sc, 1, 5);

			if(choice == -1) {
				System.out.println("Invalid Input!");
				TerminalManager.pause(sc);
				continue;
			}
			if(choice == 5) {
				return;
			}

			boolean saved;
			switch(choice) {
				case 1:  saved = this.evaluate(application);       break;
				case 2:  saved = this.recordDecision(application); break;
				case 3:  saved = this.reopen(application);         break;
				default:
					//deleting removes the record, so there is nothing left to show
					if(this.delete(application)) {
						return;
					}
					continue;
			}

			if(!saved) {
				continue;
			}

			//reload after our own successful save, so the next action uses the new revno
			try {
				application = this.applicationService.findByAppno(application.getAppno());
			}
			catch(SQLException e) {
				System.out.println("Database error " + e.getMessage());
				TerminalManager.pause(sc);
				return;
			}
			if(application == null) {
				System.out.println("The application no longer exists.");
				TerminalManager.pause(sc);
				return;
			}
		}
	}

	private boolean evaluate(ApplicationModel application) {
		System.out.print("Score (0-100): ");
		String scoreInput = this.sc.nextLine().trim();
		BigDecimal score;
		try {
			score = new BigDecimal(scoreInput);
		}
		catch(NumberFormatException e) {
			System.out.println("Score must be a number");
			TerminalManager.pause(sc);
			return false;
		}

		System.out.print("Evaluator name: ");
		String evalby = this.sc.nextLine();

		try {
			this.applicationService.evaluate(application, score, evalby);
		}
		catch(IllegalArgumentException | IllegalStateException e) {
			System.out.println(e.getMessage());
			TerminalManager.pause(sc);
			return false;
		}
		catch(SQLException e) {
			System.out.println("Database error " + e.getMessage());
			TerminalManager.pause(sc);
			return false;
		}

		System.out.println("Application evaluated!");
		TerminalManager.pause(sc);
		return true;
	}

	private boolean recordDecision(ApplicationModel application) {
		System.out.println("[1] Approve");
		System.out.println("[2] Reject");
		System.out.println("[3] Withdraw");
		System.out.print("Decision: ");
		int choice = InputValidator.getValidInt(sc, 1, 3);

		ApplicationStatus decision;
		switch(choice) {
			case 1:  decision = ApplicationStatus.APPROVED;  break;
			case 2:  decision = ApplicationStatus.REJECTED;  break;
			case 3:  decision = ApplicationStatus.WITHDRAWN; break;
			default:
				System.out.println("Invalid Input!");
				TerminalManager.pause(sc);
				return false;
		}

		if(decision == ApplicationStatus.APPROVED) {
			System.out.print("Remarks (optional): ");
		}
		else {
			System.out.print("Reason (required): ");
		}
		String remarks = this.sc.nextLine();

		try {
			this.applicationService.recordDecision(application, decision, remarks);
		}
		catch(IllegalArgumentException | IllegalStateException e) {
			System.out.println(e.getMessage());
			TerminalManager.pause(sc);
			return false;
		}
		catch(SQLException e) {
			System.out.println("Database error " + e.getMessage());
			TerminalManager.pause(sc);
			return false;
		}

		System.out.println("Decision recorded: " + decision.toDatabaseValue());
		TerminalManager.pause(sc);
		return true;
	}

	private boolean reopen(ApplicationModel application) {
		if(!this.confirm("This clears the score, evaluation date and evaluator, and returns the application to Submitted.")) {
			return false;
		}

		try {
			this.applicationService.reopenEvaluation(application);
		}
		catch(IllegalArgumentException | IllegalStateException e) {
			System.out.println(e.getMessage());
			TerminalManager.pause(sc);
			return false;
		}
		catch(SQLException e) {
			System.out.println("Database error " + e.getMessage());
			TerminalManager.pause(sc);
			return false;
		}

		System.out.println("Evaluation reopened: application is back to Submitted.");
		TerminalManager.pause(sc);
		return true;
	}

	//returns true only when the record was actually deleted
	private boolean delete(ApplicationModel application) {
		if(!this.confirm("Delete application " + application.getAppno() + " permanently?")) {
			return false;
		}

		try {
			this.applicationService.deleteApplication(application);
		}
		catch(IllegalArgumentException | IllegalStateException e) {
			System.out.println(e.getMessage());
			TerminalManager.pause(sc);
			return false;
		}
		catch(SQLException e) {
			System.out.println("Database error " + e.getMessage());
			TerminalManager.pause(sc);
			return false;
		}

		System.out.println("Application " + application.getAppno() + " deleted.");
		TerminalManager.pause(sc);
		return true;
	}

	private boolean confirm(String message) {
		System.out.println(message);
		System.out.print("Type Y to confirm: ");
		String answer = this.sc.nextLine().trim();
		if(answer.equalsIgnoreCase("Y")) {
			return true;
		}
		System.out.println("Cancelled.");
		TerminalManager.pause(sc);
		return false;
	}

	private void showDetails(ApplicationModel a) {
		System.out.println("=========== Application " + a.getAppno() + " ===========");
		System.out.println("Student no:      " + a.getStudno());
		System.out.println("Offering no:     " + a.getOfferno());
		System.out.println("Submitted:       " + a.getSubmitdt());
		System.out.println("Entry average:   " + show(a.getEntryavg()));
		System.out.println("Income:          " + show(a.getIncome()));
		System.out.println("Status:          " + a.getStatus().toDatabaseValue());
		System.out.println("Score:           " + show(a.getScore()));
		System.out.println("Evaluated on:    " + show(a.getEvaldate()));
		System.out.println("Evaluated by:    " + show(a.getEvalby()));
		System.out.println("Decision date:   " + show(a.getDecdate()));
		System.out.println("Remarks:         " + show(a.getRemarks()));
	}

	private static String show(Object value) {
		return value == null ? "-" : value.toString();
	}
}
