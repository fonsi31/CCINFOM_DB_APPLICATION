package ui;

import java.util.ArrayList;
import java.util.InputMismatchException;
import java.util.Scanner;
import java.sql.SQLException;
import enums.ProgramType;
import model.*;
import service.*;
import util.TerminalManager;

public class ProgramMenu { 
	private Scanner sc;
	private OfferingMenu offeringMenu;
	private RenewalCheckMenu renewalCheckMenu;
	private ProgramService programService;
	private OfferingService offeringService;
	
	public ProgramMenu(Scanner sc, OfferingMenu offeringMenu, RenewalCheckMenu renewalCheckMenu,
			ProgramService programService, OfferingService offeringService){
		this.sc = sc;
		this.offeringMenu = offeringMenu;
		this.renewalCheckMenu = renewalCheckMenu;
		this.programService = programService;
		this.offeringService = offeringService;
	}
	
	public void start() {
        boolean running = true;
		int choice = -1;

        while (running) {
            manageProgramMenu();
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
				createProgramScreen();
			} else if (choice == 2){
				System.out.println("Searching Program...");
			} else if (choice == 3){
				System.out.println("Editing Program...");						
			} else if (choice == 4){
				System.out.println("Deleting Program...");
			} else if (choice == 5){
				selectProgramMenu();
			} else if (choice == 0){
				System.out.println("Returning...");
				running = false;
			} else {
				System.out.println("Invalid input.");
			}
            System.out.println();
		}
	}
	
	//Select Program: choose one program, show its saved values and offerings, then open its workspace
	//(offerings and renewal checks work inside the selected program)
	private void selectProgramMenu(){
		ProgramModel program = this.promptProgram();
		if(program == null) {
			return;
		}

		boolean selecting = true;
		int selectMenuChoice = -1;

		while (selecting) {
			TerminalManager.clearScreen();
			this.showProgram(program);
			selectingMenuDecision(program);
			selectMenuChoice = -1;
			System.out.print("Enter choice: ");

			try {
				selectMenuChoice = sc.nextInt();
				sc.nextLine();
			} catch (InputMismatchException e) {
				sc.nextLine();
				selectMenuChoice = -1;
			}

			if (selectMenuChoice == 1){
				offeringMenu.start();	//TODO: pass the selected program once offering management is built
			} else if (selectMenuChoice == 2){
				renewalCheckMenu.start(program);
			} else if (selectMenuChoice == 0){
				selecting = false;
			} else {
				System.out.println("Invalid input.");
				TerminalManager.pause(sc);
			}

			//reload so the details shown are current after returning from a workspace
			try {
				ProgramModel reloaded = this.programService.getProgByProgCode(program.getProgcode());
				if(reloaded != null) {
					program = reloaded;
				}
			}
			catch(SQLException e) {
				System.out.println("Database error " + e.getMessage());
			}
		}
	}
	
	//asks for a program code until one is found; null when the user goes back
	private ProgramModel promptProgram() {
		while(true) {
			TerminalManager.clearScreen();
			System.out.println("============= Select Program =============");
			try {
				for(ProgramModel p : this.programService.getAllPrograms()) {
					System.out.printf("   %-8s %-11s %s%n", p.getProgcode(),
							p.getProgtype().toDatabaseValue(), p.getProgname());
				}
			}
			catch(SQLException e) {
				System.out.println("Database error " + e.getMessage());
			}
			System.out.println();
			System.out.print("Enter program code (0 to go back): ");
			String progcode = sc.nextLine().trim();
			if(progcode.equals("0")) {
				return null;
			}

			try {
				ProgramModel program = this.programService.getProgByProgCode(progcode);
				if(program != null) {
					return program;
				}
				System.out.println("No program found with code " + progcode + ".");
			}
			catch(SQLException e) {
				System.out.println("Database error " + e.getMessage());
			}
			TerminalManager.pause(sc);
		}
	}
	
	//saved program values and its offerings (spec: "Selection loads saved program values and offerings")
	private void showProgram(ProgramModel program) {
		System.out.println("Program:  " + program.getProgcode() + " - " + program.getProgname());
		System.out.println("Agency:   " + program.getAgencode());
		System.out.println("Model:    " + program.getProgtype().toDatabaseValue()
				+ "   Active: " + (program.isActive() == 1 ? "yes" : "no"));
		if(program.getProgtype() == ProgramType.FIRSTAWARD) {
			System.out.println("Thresholds: entry average at least " + program.getEntrymin()
					+ ", income at most " + program.getIncomecp());
		}
		else {
			System.out.println("Thresholds: at least " + program.getMinunits()
					+ " units, GPA no greater than " + program.getMaxgpa());
		}

		System.out.println();
		System.out.println("Offerings:");
		try {
			ArrayList<OfferingModel> offerings = this.offeringService.getOfferingsByProg(program.getProgcode());
			if(offerings.isEmpty()) {
				System.out.println("   (none)");
			}
			for(OfferingModel o : offerings) {
				System.out.printf("   %-10s %-10s %s to %s  slots %d  %s%n", o.getOfferno(),
						o.getStatus().toDatabaseValue(), o.getOpendt(), o.getClosedt(), o.getSlots(), o.getTitle());
			}
		}
		catch(SQLException e) {
			System.out.println("Database error " + e.getMessage());
		}
		System.out.println();
	}
	
	public void manageProgramMenu(){
			TerminalManager.clearScreen();
            System.out.println("Manage Programs: ");
            System.out.println("[1] Create Program");
            System.out.println("[2] Search Programs");
            System.out.println("[3] Edit Program");
            System.out.println("[4] Delete Program");
            System.out.println("[5] Select Program");	
            System.out.println("[0] Return to Main Menu");	
	}
	
	private void selectingMenuDecision(ProgramModel program){
            System.out.println("Manage " + program.getProgcode() + ": ");
            System.out.println("[1] Manage Offerings");
            if(program.getProgtype() == ProgramType.RENEWAL) {
                System.out.println("[2] Manage Renewal Checks");
            }
            System.out.println("[0] Return");		
	}
	
	private void createProgramScreen() {	
		String minAvg = "";
		String incomeCeiling = "";
		String minUnits = "";
		String maxGPA = "";
		String progcode = "";
		String progname = "";
		String agencode = "";
		String agenname = "";
		String progtype = "";
	
		TerminalManager.clearScreen();
		
        System.out.println("==========================================");
        System.out.println("              CREATE PROGRAM              ");
        System.out.println("==========================================");

		System.out.print("Program Code: ");
		progcode = sc.nextLine();

		System.out.print("Program Name: ");
		progname = sc.nextLine();

		System.out.print("Agency Code: ");
		agencode = sc.nextLine();

		System.out.print("Agency Name: ");
		agenname = sc.nextLine();
		
		while (true) {
			System.out.println("Select the program type: ");
			System.out.println(" - First Award");
			System.out.println(" - Renewal");
			System.out.print("Program Type: ");
			progtype = sc.nextLine();

			if (progtype.equalsIgnoreCase("First Award")) {
				System.out.print("Minimum Entry Average: ");
				minAvg = sc.nextLine();

				System.out.print("Annual Income Ceiling: ");
				incomeCeiling = sc.nextLine();
				break;

			} else if (progtype.equalsIgnoreCase("Renewal")) {
				System.out.print("Minimum Completed Units: ");
				minUnits = sc.nextLine();

				System.out.print("Maximum Acceptable GPA: ");
				maxGPA = sc.nextLine();
				break;

			} else {
				System.out.println("Invalid program type. Please try again.\n");
			}
		}
	}
	
	public static void displayPrograms() {
		//use service to retrieve applicants
	}
}