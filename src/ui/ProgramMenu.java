package ui;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Scanner;

import enums.ProgramType;
import model.*;
import service.*;
import util.ConsoleInput;
import util.InputValidator;
import util.TerminalManager;

/**
 * Program management (Member 2): create, search, edit (incl. activation), delete,
 * and Select Program, which opens the program's offering and renewal-check workspaces.
 * Collects input, calls ProgramService and shows results; the rules live in the service.
 */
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
		while(true) {
			manageProgramMenu();
			System.out.print("Enter choice: ");
			int choice = InputValidator.getValidInt(sc, 0, 5);

			switch(choice) {
				case 1: this.createProgram();     break;
				case 2: this.searchPrograms();    break;
				case 3: this.editProgram();       break;
				case 4: this.deleteProgram();     break;
				case 5: this.selectProgramMenu(); break;
				case 0: return;
				default:
					System.out.println("Invalid input.");
					TerminalManager.pause(sc);
			}
		}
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

	//---------------------------------------------------------------------------------
	// [1] Create
	//---------------------------------------------------------------------------------

	private void createProgram() {
		TerminalManager.clearScreen();
		System.out.println("==========================================");
		System.out.println("              CREATE PROGRAM              ");
		System.out.println("==========================================");

		try {
			String progcode = ConsoleInput.text(sc, "Program Code: ", null);
			if(this.programService.getProgByProgCode(progcode) != null) {
				System.out.println("Program code " + progcode + " already exists.");
				TerminalManager.pause(sc);
				return;
			}
			String progname = ConsoleInput.text(sc, "Program Name: ", null);

			//existing agency: show its saved name; new agency: ask for its name
			String agencode = ConsoleInput.text(sc, "Agency Code: ", null);
			String agenname = null;
			String savedName = this.programService.getAgencyName(agencode);
			if(savedName != null) {
				System.out.println("   Agency: " + savedName);
			}
			else {
				System.out.println("   New agency code.");
				agenname = ConsoleInput.text(sc, "Agency Name: ", null);
			}

			ProgramType progtype = this.promptModel(null);

			BigDecimal entrymin = null, incomecp = null, maxgpa = null;
			Integer minunits = null;
			if(progtype == ProgramType.FIRSTAWARD) {
				entrymin = ConsoleInput.decimal(sc, "Minimum Entry Average (0-100): ", null);
				incomecp = ConsoleInput.decimal(sc, "Annual Income Ceiling: ", null);
			}
			else {
				minunits = ConsoleInput.integer(sc, "Minimum Completed Units: ", null);
				maxgpa = ConsoleInput.decimal(sc, "Maximum Acceptable GPA (1.00-5.00): ", null);
			}

			this.programService.createProgram(progcode, progname, agencode, agenname, progtype,
					entrymin, incomecp, minunits, maxgpa);
			System.out.println("Program " + progcode.trim() + " created (active).");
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

	private void searchPrograms() {
		while(true) {
			TerminalManager.clearScreen();
			System.out.println("Search programs by:");
			System.out.println("[1] program code");
			System.out.println("[2] program name");
			System.out.println("[3] agency code");
			System.out.println("[4] agency name");
			System.out.println("[5] model (FirstAward / Renewal)");
			System.out.println("[6] active (1 = active, 0 = inactive)");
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
				ArrayList<ProgramModel> programs = this.programService.getProgramsBy(mode, identifier);
				System.out.println();
				System.out.println(programs.size() + " program(s) found");
				displayPrograms(programs);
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
	// [3] Edit (details, then activation)
	//---------------------------------------------------------------------------------

	private void editProgram() {
		ProgramModel program = this.promptProgram("Edit Program");
		if(program == null) {
			return;
		}

		try {
			TerminalManager.clearScreen();
			this.showProgram(program);
			System.out.println("Press Enter to keep the current value.");
			System.out.println("(The model can't change once the program has offerings; thresholds can't change");
			System.out.println(" while any of its applications are Submitted or Evaluated.)");
			System.out.println();

			String progname = ConsoleInput.text(sc, "Program Name [" + program.getProgname() + "]: ", program.getProgname());
			String agencode = ConsoleInput.text(sc, "Agency Code [" + program.getAgencode() + "]: ", program.getAgencode());
			ProgramType progtype = this.promptModel(program.getProgtype());

			//thresholds: keep the saved ones only when the model stays the same
			boolean sameModel = progtype == program.getProgtype();
			BigDecimal entrymin = null, incomecp = null, maxgpa = null;
			Integer minunits = null;
			if(progtype == ProgramType.FIRSTAWARD) {
				BigDecimal keepMin = sameModel ? program.getEntrymin() : null;
				BigDecimal keepCap = sameModel ? program.getIncomecp() : null;
				entrymin = ConsoleInput.decimal(sc, "Minimum Entry Average" + bracket(keepMin) + ": ", keepMin);
				incomecp = ConsoleInput.decimal(sc, "Annual Income Ceiling" + bracket(keepCap) + ": ", keepCap);
			}
			else {
				Integer keepUnits = sameModel ? program.getMinunits() : null;
				BigDecimal keepGpa = sameModel ? program.getMaxgpa() : null;
				minunits = ConsoleInput.integer(sc, "Minimum Completed Units" + bracket(keepUnits) + ": ", keepUnits);
				maxgpa = ConsoleInput.decimal(sc, "Maximum Acceptable GPA" + bracket(keepGpa) + ": ", keepGpa);
			}

			Integer active = ConsoleInput.integer(sc, "Active (1 = yes, 0 = no) [" + program.isActive() + "]: ",
					program.isActive());

			//1) details (only when something changed, so an activation-only edit doesn't bump revno twice)
			boolean detailsChanged = !progname.equals(program.getProgname())
					|| !agencode.equals(program.getAgencode())
					|| !sameModel
					|| !same(entrymin, program.getEntrymin()) || !same(incomecp, program.getIncomecp())
					|| !java.util.Objects.equals(minunits, program.getMinunits()) || !same(maxgpa, program.getMaxgpa());

			if(detailsChanged) {
				this.programService.updateProgram(program, progname, agencode, progtype,
						entrymin, incomecp, minunits, maxgpa);
				System.out.println("Program details saved.");
				program = this.programService.getProgByProgCode(program.getProgcode());	//new revno
			}

			//2) activation
			if(active != program.isActive()) {
				this.programService.setActive(program, active);
				System.out.println("Program is now " + (active == 1 ? "active." : "inactive (no new offerings)."));
			}

			if(!detailsChanged && active == program.isActive()) {
				System.out.println("Nothing changed.");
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

	private void deleteProgram() {
		ProgramModel program = this.promptProgram("Delete Program");
		if(program == null) {
			return;
		}

		TerminalManager.clearScreen();
		this.showProgram(program);
		if(!ConsoleInput.confirm(sc, "Delete program " + program.getProgcode()
				+ "? Only a program without offerings (an erroneous entry) can be deleted.")) {
			System.out.println("Cancelled.");
			TerminalManager.pause(sc);
			return;
		}

		try {
			this.programService.deleteProgram(program);
			System.out.println("Program " + program.getProgcode() + " deleted.");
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
	// [5] Select Program: the program workspace (offerings and renewal checks)
	//---------------------------------------------------------------------------------

	private void selectProgramMenu(){
		ProgramModel program = this.promptProgram("Select Program");
		if(program == null) {
			return;
		}

		while(true) {
			TerminalManager.clearScreen();
			this.showProgram(program);
			selectingMenuDecision(program);
			System.out.print("Enter choice: ");
			int choice = InputValidator.getValidInt(sc, 0, 2);

			if(choice == 1) {
				offeringMenu.start(program);
			}
			else if(choice == 2) {
				renewalCheckMenu.start(program);
			}
			else if(choice == 0) {
				return;
			}
			else {
				System.out.println("Invalid input.");
				TerminalManager.pause(sc);
			}

			//reload so the details shown are current after returning from a workspace
			try {
				ProgramModel reloaded = this.programService.getProgByProgCode(program.getProgcode());
				if(reloaded == null) {
					System.out.println("The program no longer exists.");
					TerminalManager.pause(sc);
					return;
				}
				program = reloaded;
			}
			catch(SQLException e) {
				System.out.println("Database error " + e.getMessage());
			}
		}
	}

	private void selectingMenuDecision(ProgramModel program){
		System.out.println("Manage " + program.getProgcode() + ": ");
		System.out.println("[1] Manage Offerings");
		if(program.getProgtype() == ProgramType.RENEWAL) {
			System.out.println("[2] Manage Renewal Checks");
		}
		System.out.println("[0] Return");
	}

	//---------------------------------------------------------------------------------
	// Shared helpers
	//---------------------------------------------------------------------------------

	//lists every program and asks for a code until one is found; null when the user goes back
	private ProgramModel promptProgram(String title) {
		while(true) {
			TerminalManager.clearScreen();
			System.out.println("============= " + title + " =============");
			try {
				displayPrograms(this.programService.getAllPrograms());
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

	//[1] First Award / [2] Renewal; blank keeps `keep` when editing
	private ProgramType promptModel(ProgramType keep) {
		while(true) {
			System.out.println("Program model: [1] First Award  [2] Renewal"
					+ (keep == null ? "" : "  (Enter = keep " + keep.toDatabaseValue() + ")"));
			System.out.print("Enter choice: ");
			String input = sc.nextLine().trim();
			if(input.isEmpty() && keep != null) {
				return keep;
			}
			if(input.equals("1")) {
				return ProgramType.FIRSTAWARD;
			}
			if(input.equals("2")) {
				return ProgramType.RENEWAL;
			}
			System.out.println("Choose 1 or 2.");
		}
	}

	//saved program values and its offerings (spec: "Selection loads saved program values and offerings")
	private void showProgram(ProgramModel program) {
		String agencyName = null;
		try {
			agencyName = this.programService.getAgencyName(program.getAgencode());
		}
		catch(SQLException e) {
			//name is only for display
		}

		System.out.println("Program:  " + program.getProgcode() + " - " + program.getProgname());
		System.out.println("Agency:   " + program.getAgencode() + (agencyName == null ? "" : " - " + agencyName));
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

	public static void displayPrograms(ArrayList<ProgramModel> programs) {
		if(programs.isEmpty()) {
			System.out.println("No programs found.");
			return;
		}
		System.out.printf("%-8s %-8s %-11s %-7s %-22s %s%n", "Code", "Agency", "Model", "Active", "Thresholds", "Name");
		for(ProgramModel p : programs) {
			String thresholds = (p.getProgtype() == ProgramType.FIRSTAWARD)
					? "avg>=" + p.getEntrymin() + " inc<=" + p.getIncomecp()
					: "units>=" + p.getMinunits() + " gpa<=" + p.getMaxgpa();
			System.out.printf("%-8s %-8s %-11s %-7s %-22s %s%n", p.getProgcode(), p.getAgencode(),
					p.getProgtype().toDatabaseValue(), p.isActive() == 1 ? "yes" : "no", thresholds, p.getProgname());
		}
	}

	private static String bracket(Object value) {
		return value == null ? "" : " [" + value + "]";
	}

	private static boolean same(BigDecimal a, BigDecimal b) {
		if(a == null || b == null) {
			return a == b;
		}
		return a.compareTo(b) == 0;
	}
}
