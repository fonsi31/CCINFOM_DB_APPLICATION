package ui;

import java.util.ArrayList;
import java.util.Scanner;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.sql.*;

import enums.*;
import model.*;
import service.*;
import util.InputValidator;
import util.TerminalManager;

/**
 * Document-submission management (Member 4).
 * Collects input, calls DocumentService and shows results. All rules
 * (status, dates, required categories, stale edits) are enforced in the service.
 */
public class DocumentsMenu {

	private Scanner sc;
	private DocumentService documentService;
	private ApplicationService applicationService;

	public DocumentsMenu(Scanner sc, DocumentService documentService, ApplicationService applicationService) {
		this.sc = sc;
		this.documentService = documentService;
		this.applicationService = applicationService;
	}

	public void run() {
		while(true) {
			TerminalManager.clearScreen();
			System.out.println("============= Document Management =============");
			System.out.println("[1] Add document (record a receipt)");
			System.out.println("[2] View an application's documents");
			System.out.println("[3] Verify document (Accept / Reject)");
			System.out.println("[4] Replace document (corrected copy)");
			System.out.println("[5] Delete document");
			System.out.println("[6] Search documents");
			System.out.println("[7] Back");
			System.out.print("Enter choice: ");
			int choice = InputValidator.getValidInt(sc, 1, 7);

			switch(choice) {
				case 1: this.addDocument();     break;
				case 2: this.viewDocuments();   break;
				case 3: this.verifyDocument();  break;
				case 4: this.replaceDocument(); break;
				case 5: this.deleteDocument();  break;
				case 6: this.searchDocuments(); break;
				case 7: return;
				default:
					System.out.println("Invalid Input!");
					TerminalManager.pause(sc);
			}
		}
	}

	//---------------------------------------------------------------------------------
	// [1] Add
	//---------------------------------------------------------------------------------

	private void addDocument() {
		TerminalManager.clearScreen();
		ApplicationModel application = this.promptApplication();
		if(application == null) {
			return;
		}

		try {
			if(application.getStatus() != ApplicationStatus.SUBMITTED) {
				System.out.println("Documents can only be added while the application is Submitted.");
				TerminalManager.pause(sc);
				return;
			}

			//offer only required categories that have no record yet
			ArrayList<DocType> missing = new ArrayList<>();
			for(DocType type : this.documentService.getRequiredDocTypes(application)) {
				if(this.documentService.findDocument(application.getAppno(), type) == null) {
					missing.add(type);
				}
			}  
			if(missing.isEmpty()) {
				System.out.println("All required documents are already recorded. Use Replace to record a corrected copy.");
				TerminalManager.pause(sc);
				return;
			}

			DocType doctype = this.chooseDocType("Category to add", missing);
			if(doctype == null) {
				return;
			}

			LocalDate recvdate = this.promptDate("Received date (YYYY-MM-DD, blank = today): ");
			if(recvdate == null && !this.lastDateWasBlank) {
				return;
			}

			System.out.print("Document reference: ");
			String docref = sc.nextLine();

			this.documentService.createDocument(application.getAppno(), doctype, recvdate, docref);
			System.out.println(doctype.toDatabaseValue() + " recorded for " + application.getAppno() + " (Pending).");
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
	// [2] View
	//---------------------------------------------------------------------------------

	private void viewDocuments() {
		TerminalManager.clearScreen();
		ApplicationModel application = this.promptApplication();
		if(application == null) {
			return;
		}
		//promptApplication already printed the application header and its document list
		TerminalManager.pause(sc);
	}

	//---------------------------------------------------------------------------------
	// [3] Verify
	//---------------------------------------------------------------------------------

	private void verifyDocument() {
		TerminalManager.clearScreen();
		ApplicationModel application = this.promptApplication();
		if(application == null) {
			return;
		}

		try {
			DocumentModel document = this.chooseExistingDocument(application, "Document to verify");
			if(document == null) {
				return;
			}

			boolean correction = this.confirmCorrectionIfEvaluated(application);
			if(application.getStatus() == ApplicationStatus.EVALUATED && !correction) {
				return;
			}

			System.out.println("[1] Accept");
			System.out.println("[2] Reject");
			System.out.print("Result: ");
			int choice = InputValidator.getValidInt(sc, 1, 2);
			if(choice == -1) {
				System.out.println("Invalid Input!");
				TerminalManager.pause(sc);
				return;
			}
			DocumentResult result = (choice == 1) ? DocumentResult.ACCEPTED : DocumentResult.REJECTED;

			System.out.print("Verified by (staff name): ");
			String verifyby = sc.nextLine();

			System.out.print(result == DocumentResult.REJECTED
					? "Reason for rejection (required): "
					: "Notes (optional): ");
			String notes = sc.nextLine();

			if(correction) {
				this.documentService.verifyDocumentWithCorrection(document, result, verifyby, notes);
				System.out.println("Document " + result.toDatabaseValue()
						+ ". Evaluation cleared: application is back to Submitted.");
			}
			else {
				this.documentService.verifyDocument(document, result, verifyby, notes);
				System.out.println("Document " + result.toDatabaseValue() + ".");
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
	// [4] Replace
	//---------------------------------------------------------------------------------

	private void replaceDocument() {
		TerminalManager.clearScreen();
		ApplicationModel application = this.promptApplication();
		if(application == null) {
			return;
		}

		try {
			DocumentModel document = this.chooseExistingDocument(application, "Document to replace");
			if(document == null) {
				return;
			}

			boolean correction = this.confirmCorrectionIfEvaluated(application);
			if(application.getStatus() == ApplicationStatus.EVALUATED && !correction) {
				return;
			}

			System.out.println("The replacement resets verification to Pending.");
			LocalDate recvdate = this.promptDate("New received date (YYYY-MM-DD, blank = today): ");
			if(recvdate == null && !this.lastDateWasBlank) {
				return;
			}

			System.out.print("New document reference: ");
			String docref = sc.nextLine();

			if(correction) {
				this.documentService.replaceDocumentWithCorrection(document, recvdate, docref);
				System.out.println("Document replaced (Pending). Evaluation cleared: application is back to Submitted.");
			}
			else {
				this.documentService.replaceDocument(document, recvdate, docref);
				System.out.println("Document replaced (Pending).");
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
	// [5] Delete
	//---------------------------------------------------------------------------------

	private void deleteDocument() {
		TerminalManager.clearScreen();
		ApplicationModel application = this.promptApplication();
		if(application == null) {
			return;
		}

		try {
			DocumentModel document = this.chooseExistingDocument(application, "Document to delete");
			if(document == null) {
				return;
			}

			System.out.println("Delete the " + document.getDoctype().toDatabaseValue()
					+ " record of " + document.getAppno() + "? Only erroneous records should be deleted.");
			System.out.print("Type Y to confirm: ");
			if(!sc.nextLine().trim().equalsIgnoreCase("Y")) {
				System.out.println("Cancelled.");
				TerminalManager.pause(sc);
				return;
			}

			this.documentService.deleteDocument(document);
			System.out.println("Document deleted.");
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
	// [6] Search
	//---------------------------------------------------------------------------------

	private void searchDocuments() {
		while(true) {
			TerminalManager.clearScreen();
			System.out.println("Search documents by:");
			System.out.println("[1] application (appno)");
			System.out.println("[2] category (Identity, Grades, Income, Enrollment)");
			System.out.println("[3] student (student number or name)");
			System.out.println("[4] offering (offerno)");
			System.out.println("[5] document reference");
			System.out.println("[6] current result (Pending, Accepted, Rejected)");
			System.out.println("[7] received date range");
			System.out.println("[8] verification date range");
			System.out.println("[9] back");
			System.out.print("Enter choice: ");
			int mode = InputValidator.getValidInt(sc, 1, 9);

			if(mode == -1) {
				System.out.println("Invalid Input!");
				TerminalManager.pause(sc);
				continue;
			}
			if(mode == 9) {
				return;
			}

			String identifier = null;
			String from = null;
			String to = null;
			if(mode == 7 || mode == 8) {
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
				ArrayList<DocumentModel> documents = this.documentService.getDocumentsBy(mode, identifier, from, to);
				System.out.println();
				System.out.println(documents.size() + " document(s) found");
				displayDocuments(documents, true);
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
	// Shared helpers
	//---------------------------------------------------------------------------------

	//asks for an appno, loads it, and prints its context (status, model, required list, documents)
	//returns null when the user goes back or the application is not found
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
			this.showApplicationContext(application);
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

	private void showApplicationContext(ApplicationModel application) throws SQLException {
		ProgramType model = this.documentService.getProgramType(application);
		ArrayList<DocType> required = this.documentService.getRequiredDocTypes(application);

		System.out.println();
		System.out.println("Application " + application.getAppno()
				+ " | student " + application.getStudno()
				+ " | offering " + application.getOfferno()
				+ " | status " + application.getStatus().toDatabaseValue());
		System.out.println("Program model: " + model.toDatabaseValue());
		System.out.println("Required documents:");
		for(DocType type : required) {
			DocumentModel doc = this.documentService.findDocument(application.getAppno(), type);
			String state = (doc == null) ? "MISSING" : doc.getResult().toDatabaseValue();
			System.out.printf("   %-11s %s%n", type.toDatabaseValue(), state);
		}

		ArrayList<DocumentModel> documents = this.documentService.getDocumentsOf(application.getAppno());
		System.out.println();
		displayDocuments(documents, false);
		System.out.println();
	}

	//lets the user pick one of the application's recorded documents
	private DocumentModel chooseExistingDocument(ApplicationModel application, String prompt) throws SQLException {
		ArrayList<DocumentModel> documents = this.documentService.getDocumentsOf(application.getAppno());
		if(documents.isEmpty()) {
			System.out.println("This application has no recorded documents.");
			TerminalManager.pause(sc);
			return null;
		}

		ArrayList<DocType> types = new ArrayList<>();
		for(DocumentModel d : documents) {
			types.add(d.getDoctype());
		}

		DocType type = this.chooseDocType(prompt, types);
		if(type == null) {
			return null;
		}
		return this.documentService.findDocument(application.getAppno(), type);
	}

	//numbered category choice; saves the actual category, not the menu number
	private DocType chooseDocType(String prompt, ArrayList<DocType> options) {
		System.out.println(prompt + ":");
		for(int i = 0; i < options.size(); i++) {
			System.out.println("[" + (i + 1) + "] " + options.get(i).toDatabaseValue());
		}
		System.out.println("[0] Back");
		System.out.print("Enter choice: ");
		int choice = InputValidator.getValidInt(sc, 0, options.size());

		if(choice == -1) {
			System.out.println("Invalid Input!");
			TerminalManager.pause(sc);
			return null;
		}
		if(choice == 0) {
			return null;
		}
		return options.get(choice - 1);
	}

	//on an Evaluated application, explains the consequence and asks for explicit authorization
	//returns true only when the user authorizes the correction
	private boolean confirmCorrectionIfEvaluated(ApplicationModel application) {
		if(application.getStatus() != ApplicationStatus.EVALUATED) {
			return false;
		}
		System.out.println();
		System.out.println("This application is Evaluated (score " + application.getScore()
				+ " by " + application.getEvalby() + " on " + application.getEvaldate() + ").");
		System.out.println("Changing its evidence CLEARS that evaluation and returns the application to Submitted.");
		System.out.print("Type Y to authorize the correction: ");
		if(sc.nextLine().trim().equalsIgnoreCase("Y")) {
			return true;
		}
		System.out.println("Cancelled.");
		TerminalManager.pause(sc);
		return false;
	}

	//blank input means "use today" (returns null with lastDateWasBlank = true);
	//invalid input prints a message and returns null with lastDateWasBlank = false
	private boolean lastDateWasBlank;

	private LocalDate promptDate(String prompt) {
		System.out.print(prompt);
		String input = sc.nextLine().trim();
		if(input.isEmpty()) {
			this.lastDateWasBlank = true;
			return null;
		}
		this.lastDateWasBlank = false;
		try {
			return LocalDate.parse(input);
		}
		catch(DateTimeParseException e) {
			System.out.println("Dates must use the format YYYY-MM-DD");
			TerminalManager.pause(sc);
			return null;
		}
	}

	public static void displayDocuments(ArrayList<DocumentModel> documents, boolean showAppno) {
		if(documents.isEmpty()) {
			System.out.println("No documents recorded.");
			return;
		}
		if(showAppno) {
			System.out.printf("%-12s ", "Appno");
		}
		System.out.printf("%-11s %-10s %-20s %-9s %-10s %-20s %s%n",
				"Category", "Received", "Reference", "Result", "Verified", "Verified by", "Notes");
		for(DocumentModel d : documents) {
			if(showAppno) {
				System.out.printf("%-12s ", d.getAppno());
			}
			System.out.printf("%-11s %-10s %-20s %-9s %-10s %-20s %s%n",
					d.getDoctype().toDatabaseValue(),
					d.getRecvdate(),
					d.getDocref(),
					d.getResult().toDatabaseValue(),
					d.getVerdate() == null ? "-" : d.getVerdate().toString(),
					d.getVerifyby() == null ? "-" : d.getVerifyby(),
					d.getNotes() == null ? "" : d.getNotes());
		}
	}
}
