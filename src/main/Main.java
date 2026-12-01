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
		
		//database connectivity instantiation (see util.DBConnection)
		String database = System.getenv().getOrDefault("CCINFOM_DB_NAME", "g08_scholapp");
		String url = "jdbc:mysql://localhost:3306/" + database;
		String user = "ccinfom_app";
		String pw = new String(System.console().readPassword("MySQL password: "));
		DBConnection dbconn = new DBConnection(url, user, pw);
		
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
		OfferingService offeringService = new OfferingService(offeringDAO);
		ProgramService programService = new ProgramService(programDAO);
		ApplicationService applicationService = new ApplicationService(applicationDAO, programService,
				offeringService, applicantService);
		DocumentService documentService = new DocumentService(applicationService, offeringService,
				programService, documentDAO);
		RenewCheckService renewCheckService = new RenewCheckService(applicationService, offeringService,
				programService, renewCheckDAO);
		ReportService reportService = new ReportService(reportDAO);	
		//menus/uis (built innermost first, then passed to the menus that open them)
		OfferingMenu offeringMenu = new OfferingMenu(sc);
		RenewalCheckMenu renewalCheckMenu = new RenewalCheckMenu(sc, renewCheckService,
				applicationService, applicantService);
		ProgramMenu programMenu = new ProgramMenu(sc, offeringMenu, renewalCheckMenu,
				programService, offeringService);
		
		CreateApplicationMenu createApplicationMenu = new CreateApplicationMenu(sc, applicantService,
				offeringService, applicationService, programService);
		ApplicationSearchMenu applicationSearchMenu = new ApplicationSearchMenu(applicationService, sc);
		EditApplicationMenu editApplicationMenu = new EditApplicationMenu(applicationService, sc);
		SelectApplicationMenu selectApplicationMenu = new SelectApplicationMenu(applicationService, sc);
		ApplicationMenu applicationMenu = new ApplicationMenu(sc, createApplicationMenu, applicationSearchMenu,
				editApplicationMenu, selectApplicationMenu);
		
		ApplicantMenu applicantMenu = new ApplicantMenu(sc);
		DocumentsMenu documentsMenu = new DocumentsMenu(sc, documentService, applicationService);
		ReportsMenu reportsMenu = new ReportsMenu(sc, reportService);
		
		MainMenu mainMenu = new MainMenu(sc, applicantMenu, programMenu,
				applicationMenu, documentsMenu, reportsMenu);
		mainMenu.start();
	}

}
