package ui;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Scanner;

import enums.OfferingStatus;
import model.*;
import service.*;
import util.ConsoleInput;
import util.InputValidator;
import util.TerminalManager;

/**
 * Offering workflow (Member 2), opened from Programs > Select Program.
 * Works inside the selected program: only that program's offerings are listed and changed.
 * Collects input, calls OfferingService and shows results; the rules live in the service.
 */
public class OfferingMenu {
	private Scanner sc;
	private OfferingService offeringService;
	private ApplicationService applicationService;
	private ProgramModel program;	//the program selected in ProgramMenu

	public OfferingMenu(Scanner sc, OfferingService offeringService, ApplicationService applicationService){
		this.sc = sc;
		this.offeringService = offeringService;
		this.applicationService = applicationService;
	}

	//opens the workspace for the selected program
	public void start(ProgramModel program) {
		if(program == null) {
			return;
		}
		this.program = program;

		while(true) {
			manageOfferingsMenu();
			System.out.print("Enter choice: ");
			int choice = InputValidator.getValidInt(sc, 0, 5);

			switch(choice) {
				case 1: this.createOffering();  break;
				case 2: this.searchOfferings(); break;
				case 3: this.editOffering();    break;
				case 4: this.deleteOffering();  break;
				case 5: this.changeStatus();    break;
				case 0: return;
				default:
					System.out.println("Invalid input.");
					TerminalManager.pause(sc);
			}
		}
	}

	public void manageOfferingsMenu(){
		TerminalManager.clearScreen();
		System.out.println("Manage Offerings - " + this.program.getProgcode() + " " + this.program.getProgname()
				+ (this.program.isActive() == 1 ? "" : "  (INACTIVE: no new offerings)"));
		System.out.println();
		this.listOfferings();
		System.out.println("[1] Create Offering");
		System.out.println("[2] Search Offerings");
		System.out.println("[3] Edit Offering");
		System.out.println("[4] Delete Offering");
		System.out.println("[5] Open / Close / Cancel Offering");
		System.out.println("[0] Return");
	}

	//---------------------------------------------------------------------------------
	// [1] Create
	//---------------------------------------------------------------------------------

	private void createOffering() {
		TerminalManager.clearScreen();
		System.out.println("=========== Create Offering (" + this.program.getProgcode() + ") ===========");
		if(this.program.isActive() != 1) {
			System.out.println("Program " + this.program.getProgcode() + " is inactive: new offerings can't be created.");
			TerminalManager.pause(sc);
			return;
		}
		System.out.println("New offerings start as Planned. Dates may be in the future.");

		try {
			String title = ConsoleInput.text(sc, "Title: ", null);
			LocalDate opendt = ConsoleInput.date(sc, "Application opens (YYYY-MM-DD): ", null);
			LocalDate closedt = ConsoleInput.date(sc, "Application closes (YYYY-MM-DD): ", null);
			LocalDate coverst = ConsoleInput.date(sc, "Coverage starts (YYYY-MM-DD): ", null);
			LocalDate coverend = ConsoleInput.date(sc, "Coverage ends (YYYY-MM-DD): ", null);
			int slots = ConsoleInput.integer(sc, "Slots (available awards): ", null);
			String remarks = ConsoleInput.optionalText(sc, "Remarks (optional): ", null);

			String offerno = this.offeringService.createOffering(this.program.getProgcode(), title,
					opendt, closedt, coverst, coverend, slots, remarks);
			System.out.println("Offering " + offerno + " created (Planned).");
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
	// [2] Search (within the selected program)
	//---------------------------------------------------------------------------------

	private void searchOfferings() {
		while(true) {
			TerminalManager.clearScreen();
			System.out.println("Search offerings of " + this.program.getProgcode() + " by:");
			System.out.println("[1] offering reference (offerno)");
			System.out.println("[2] status (Planned, Open, Closed, Cancelled)");
			System.out.println("[3] application window overlapping a date range");
			System.out.println("[4] coverage period overlapping a date range");
			System.out.println("[0] back");
			System.out.print("Enter choice: ");
			int choice = InputValidator.getValidInt(sc, 0, 4);

			if(choice == -1) {
				System.out.println("Invalid input.");
				TerminalManager.pause(sc);
				continue;
			}
			if(choice == 0) {
				return;
			}

			//OfferingService modes: 1 offerno, 3 status, 4 application window, 5 coverage
			int mode = new int[] {0, 1, 3, 4, 5}[choice];
			String identifier = null, from = null, to = null;
			if(choice == 3 || choice == 4) {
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
				ArrayList<OfferingModel> found = new ArrayList<>();
				for(OfferingModel o : this.offeringService.getOfferingsBy(mode, identifier, from, to)) {
					if(o.getProgcode().equals(this.program.getProgcode())) {	//stay inside the selected program
						found.add(o);
					}
				}
				System.out.println();
				System.out.println(found.size() + " offering(s) found");
				displayOfferings(found);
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

	private void editOffering() {
		OfferingModel offering = this.promptOffering("Edit Offering");
		if(offering == null) {
			return;
		}
		if(offering.getStatus() == OfferingStatus.CANCELED) {
			System.out.println("Cancelled offerings are final records and can't be edited.");
			TerminalManager.pause(sc);
			return;
		}

		try {
			System.out.println("Press Enter to keep the current value. Remarks: type - to clear.");
			System.out.println("(The window can't exclude existing submissions; slots can't go below current approvals.)");
			System.out.println();

			String title = ConsoleInput.text(sc, "Title [" + offering.getTitle() + "]: ", offering.getTitle());
			LocalDate opendt = ConsoleInput.date(sc, "Application opens [" + offering.getOpendt() + "]: ", offering.getOpendt());
			LocalDate closedt = ConsoleInput.date(sc, "Application closes [" + offering.getClosedt() + "]: ", offering.getClosedt());
			LocalDate coverst = ConsoleInput.date(sc, "Coverage starts [" + offering.getCoverstart() + "]: ", offering.getCoverstart());
			LocalDate coverend = ConsoleInput.date(sc, "Coverage ends [" + offering.getCoverend() + "]: ", offering.getCoverend());
			int slots = ConsoleInput.integer(sc, "Slots [" + offering.getSlots() + "]: ", offering.getSlots());
			String remarks = ConsoleInput.optionalText(sc,
					"Remarks [" + (offering.getRemarks() == null ? "" : offering.getRemarks()) + "]: ", offering.getRemarks());

			this.offeringService.editOffering(offering, title, opendt, closedt, coverst, coverend, slots, remarks);
			System.out.println("Offering " + offering.getOfferno() + " updated.");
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

	private void deleteOffering() {
		OfferingModel offering = this.promptOffering("Delete Offering");
		if(offering == null) {
			return;
		}

		if(!ConsoleInput.confirm(sc, "Delete offering " + offering.getOfferno()
				+ "? Only an erroneous Planned offering without applications can be deleted.")) {
			System.out.println("Cancelled.");
			TerminalManager.pause(sc);
			return;
		}

		try {
			this.offeringService.deleteOffering(offering);
			System.out.println("Offering " + offering.getOfferno() + " deleted.");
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
	// [5] Open / Close / Cancel
	//---------------------------------------------------------------------------------

	private void changeStatus() {
		OfferingModel offering = this.promptOffering("Open / Close / Cancel Offering");
		if(offering == null) {
			return;
		}

		System.out.println("Current status: " + offering.getStatus().toDatabaseValue());
		System.out.println("[1] Open    (Planned -> Open; today must be inside the application window)");
		System.out.println("[2] Close   (Open -> Closed; submissions already received keep being processed)");
		System.out.println("[3] Cancel  (Planned/Open/Closed -> Cancelled; a reason is required)");
		System.out.println("[0] Back");
		System.out.print("Enter choice: ");
		int choice = InputValidator.getValidInt(sc, 0, 3);

		try {
			switch(choice) {
				case 1:
					this.offeringService.openOffering(offering);
					System.out.println("Offering " + offering.getOfferno() + " is now Open.");
					break;
				case 2:
					if(!ConsoleInput.confirm(sc, "Close intake for " + offering.getOfferno() + "?")) {
						System.out.println("Cancelled.");
						break;
					}
					this.offeringService.closeOffering(offering);
					System.out.println("Offering " + offering.getOfferno() + " is now Closed.");
					break;
				case 3:
					System.out.println("Cancelling blocks new submissions and approvals. Existing applications are kept;");
					System.out.println("record an explained outcome (reject/withdraw) for them afterwards.");
					String reason = ConsoleInput.text(sc, "Reason for cancellation: ", null);
					if(!ConsoleInput.confirm(sc, "Cancel offering " + offering.getOfferno() + "?")) {
						System.out.println("Cancelled.");
						break;
					}
					this.offeringService.cancelOffering(offering, reason);
					System.out.println("Offering " + offering.getOfferno() + " is now Cancelled.");
					break;
				case 0:
					return;
				default:
					System.out.println("Invalid input.");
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
	// Shared helpers
	//---------------------------------------------------------------------------------

	//asks for an offerno of the selected program, then shows it with its applications
	//(spec: "Loading includes saved values and applications"); null when going back
	private OfferingModel promptOffering(String title) {
		while(true) {
			TerminalManager.clearScreen();
			System.out.println("=========== " + title + " (" + this.program.getProgcode() + ") ===========");
			this.listOfferings();
			System.out.print("Enter offering no (0 to go back): ");
			String offerno = sc.nextLine().trim();
			if(offerno.equals("0")) {
				return null;
			}

			try {
				OfferingModel offering = this.offeringService.getOfferingByOfferno(offerno);
				if(offering == null) {
					System.out.println("No offering found with number " + offerno + ".");
				}
				else if(!offering.getProgcode().equals(this.program.getProgcode())) {
					System.out.println("Offering " + offerno + " belongs to program " + offering.getProgcode()
							+ ", not " + this.program.getProgcode() + ".");
				}
				else {
					this.showOffering(offering);
					return offering;
				}
			}
			catch(SQLException e) {
				System.out.println("Database error " + e.getMessage());
			}
			TerminalManager.pause(sc);
		}
	}

	private void listOfferings() {
		try {
			displayOfferings(this.offeringService.getOfferingsByProg(this.program.getProgcode()));
		}
		catch(SQLException e) {
			System.out.println("Database error " + e.getMessage());
		}
		System.out.println();
	}

	private void showOffering(OfferingModel o) throws SQLException {
		System.out.println();
		System.out.println("Offering:     " + o.getOfferno() + " - " + o.getTitle());
		System.out.println("Status:       " + o.getStatus().toDatabaseValue());
		System.out.println("Application:  " + o.getOpendt() + " to " + o.getClosedt());
		System.out.println("Coverage:     " + o.getCoverstart() + " to " + o.getCoverend());
		System.out.println("Slots:        " + o.getSlots());
		System.out.println("Remarks:      " + (o.getRemarks() == null ? "-" : o.getRemarks()));

		ArrayList<ApplicationModel> applications = this.applicationService.getApplicationsBy(4, o.getOfferno(), null, null);
		int approved = 0;
		for(ApplicationModel a : applications) {
			if(a.getStatus() == enums.ApplicationStatus.APPROVED) {
				approved++;
			}
		}
		System.out.println("Applications: " + applications.size() + " (" + approved + " approved)");
		for(ApplicationModel a : applications) {
			System.out.println("   " + a.getAppno() + "  student " + a.getStudno() + "  submitted " + a.getSubmitdt()
					+ "  " + a.getStatus().toDatabaseValue());
		}
		System.out.println();
	}

	public static void displayOfferings(ArrayList<OfferingModel> offerings) {
		if(offerings.isEmpty()) {
			System.out.println("No offerings found.");
			return;
		}
		System.out.printf("%-10s %-10s %-23s %-23s %5s  %s%n", "Offer no", "Status", "Application window",
				"Coverage", "Slots", "Title");
		for(OfferingModel o : offerings) {
			System.out.printf("%-10s %-10s %-23s %-23s %5d  %s%n", o.getOfferno(), o.getStatus().toDatabaseValue(),
					o.getOpendt() + " to " + o.getClosedt(), o.getCoverstart() + " to " + o.getCoverend(),
					o.getSlots(), o.getTitle());
		}
	}
}
