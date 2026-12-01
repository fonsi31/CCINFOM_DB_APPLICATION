package main;
import ui.*;
import service.*;
import dao.*;
import util.*;
import java.util.Scanner;

public class Main {

	public static void main(String[] args) {
		
		//Scanner
		Scanner sc = new Scanner(System.in);
		
		//database connectivity instantiation (see DBConfig.java and DBConnection.java)
		DBConfig config = DBConfig.load(sc);
		DBConnection dbconn = new DBConnection(config.getUrl(), config.getUser(), config.getPassword());
		
		//daos
		ApplicationDAO applicationDAO = new ApplicationDAO(dbconn);
		ProgramDAO programDAO = new ProgramDAO(dbconn);
		OfferingDAO offeringDAO = new OfferingDAO(dbconn);
		ApplicantDAO applicantDAO = new ApplicantDAO(dbconn);
		ReportDAO reportDAO = new ReportDAO(dbconn);
		DocumentDAO documentDAO = new DocumentDAO(dbconn);
		RenewCheckDAO renewCheckDAO = new RenewCheckDAO(dbconn);
		
		//services
		ApplicantService applicantService = new ApplicantService(applicantDAO);
		ProgramService programService = new ProgramService(programDAO);
		OfferingService offeringService = new OfferingService(offeringDAO, programService);
		ApplicationService applicationService = new ApplicationService(applicationDAO, programService,
				offeringService, applicantService);
		DocumentService documentService = new DocumentService(applicationService, offeringService,
				programService, documentDAO);
		RenewCheckService renewCheckService = new RenewCheckService(applicationService, offeringService,
				programService, renewCheckDAO);
		ReportService reportService = new ReportService(reportDAO);	
		//menus/uis (built innermost first, then passed to the menus that open them)
		OfferingMenu offeringMenu = new OfferingMenu(sc, offeringService, applicationService);
		RenewalCheckMenu renewalCheckMenu = new RenewalCheckMenu(sc, renewCheckService,
				applicationService, applicantService);
		ProgramMenu programMenu = new ProgramMenu(sc, offeringMenu, renewalCheckMenu,
				programService, offeringService);
		
		CreateApplicationMenu createApplicationMenu = new CreateApplicationMenu(sc, applicantService,
				offeringService, applicationService, programService);
		ApplicationSearchMenu applicationSearchMenu = new ApplicationSearchMenu(applicationService, sc);
		EditApplicationMenu editApplicationMenu = new EditApplicationMenu(applicationService, sc);
		SelectApplicationMenu selectApplicationMenu = new SelectApplicationMenu(applicationService, sc,
				applicantService, offeringService, programService, documentService, renewCheckService);
		ApplicationMenu applicationMenu = new ApplicationMenu(sc, createApplicationMenu, applicationSearchMenu,
				editApplicationMenu, selectApplicationMenu);
		
		ApplicantMenu applicantMenu = new ApplicantMenu(sc, applicantService, applicationService);
		DocumentsMenu documentsMenu = new DocumentsMenu(sc, documentService, applicationService);
		ReportsMenu reportsMenu = new ReportsMenu(sc, reportService);
		
		MainMenu mainMenu = new MainMenu(sc, applicantMenu, programMenu,
				applicationMenu, documentsMenu, reportsMenu);
		mainMenu.start();
	}

}
