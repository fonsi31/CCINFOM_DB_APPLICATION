package ui;
import java.util.Scanner;

import enums.ProgramType;
import service.*;
import model.*;
import util.*;

import java.math.BigDecimal;
import java.sql.*;

public class CreateApplicationMenu {
	
	private Scanner sc;
	private ApplicantService applicantService;
	private OfferingService offeringService;
	private ApplicationService applicationService;
	private ProgramService programService;
	
	public CreateApplicationMenu(Scanner sc, ApplicantService applicantService,
			OfferingService offeringService, ApplicationService applicationService,
			ProgramService programService) {
		this.sc = sc;
		this.applicantService = applicantService;
		this.offeringService = offeringService;
		this.applicationService = applicationService;
		this.programService = programService;
	}
	
	public void run() {
		
		String applicantno;
		String offerno;
		
		while (true) {
			TerminalManager.clearScreen();
			System.out.println("=========== Applicant Selection ============");
			ApplicantMenu.displayApplicants();
			System.out.print("Please enter applicant no (0 to go back): ");
			applicantno = sc.nextLine();
			
			if (applicantno.equals("0")) {
				break;
			}
			
			ApplicantModel applicant;
			try {
				applicant = this.applicantService.findByStudno(applicantno);
			}
			catch(SQLException e) {
				System.out.println("Database error " + e.getMessage());
				TerminalManager.pause(sc);
				continue;
			}
			
			if(applicant == null) {
				System.out.println("No applicant found!");
				TerminalManager.pause(sc);
				continue;
			}
			
			System.out.println("Select an offering to apply on (0 to go back): ");
			ApplicationMenu.displayOfferings();
			System.out.print("Please enter offer no (0 to go back): ");
			offerno = sc.nextLine();
			offerno = offerno.trim();
			
			if (offerno.equals("0")) {
				break;
			}
			
			OfferingModel offering;
			ProgramModel program;
			try {
				offering = this.offeringService.getOfferingByOfferno(offerno);
				if(offering == null) {
					System.out.println("No offering found!");
					TerminalManager.pause(sc);
					continue;
				}
				program = this.programService.getProgByProgCode(offering.getProgcode());
			}
			catch(SQLException e) {
				System.out.println("Database error " + e.getMessage());
				TerminalManager.pause(sc);
				continue;
			}
			
			
			if(program == null) {
				System.out.println("No program found!");
				TerminalManager.pause(sc);
				continue;
			}
			
			BigDecimal entryavg = null;
			BigDecimal income = null;
			
			if (program.getProgtype() == ProgramType.FIRSTAWARD) {
				entryavg = InputValidator.getValidEntryavg(sc);
				income = InputValidator.getValidIncome(sc);
				if (entryavg == null || income == null) {
					System.out.println("Invalid Input for entryavg or income or both!");
					TerminalManager.pause(sc);
					continue;
				}
			}
			
			String appno;
			try {
				appno = this.applicationService.createApplication(applicant, offering, entryavg, income);
				System.out.println("Application: " + appno + " submitted!");
				TerminalManager.pause(sc);
			}
			catch(IllegalArgumentException e) {
				System.out.println(e.getMessage());
				TerminalManager.pause(sc);
			}
			catch(SQLException e) {
				System.out.println("Database error " + e.getMessage());
				TerminalManager.pause(sc);
			}
			catch(IllegalStateException e) {
				System.out.println(e.getMessage());
				TerminalManager.pause(sc);
			}
			
		}
	}
}