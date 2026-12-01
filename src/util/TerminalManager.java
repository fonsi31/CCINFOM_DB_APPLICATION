package util;
import java.util.Scanner;

public class TerminalManager {
	
	private TerminalManager() {
		// Prevent Instantiation
	}
	
	public static void clearScreen() {
		if (System.console() == null) {
			System.out.println();
			System.out.println("============================================================");
			return;
		}
		try {
	        if (System.getProperty("os.name").toLowerCase().contains("windows")) {
	            //cmd / PowerShell: run the real cls command in this same window
	            new ProcessBuilder("cmd", "/c", "cls").inheritIO().start().waitFor();
	        }
	        else {
	            //Mac / Linux terminals: ANSI "move cursor home" + "clear screen"
	            System.out.print("\033[H\033[2J");
	            System.out.flush();
	        }
	    }
	    catch (Exception e) {
	        System.out.println();   //if clearing fails, just continue on a new line
	    }
	}
	
	public static void pause(Scanner sc) {
		System.out.println("\nPress Enter to continue...");
		sc.nextLine();
	}
}
