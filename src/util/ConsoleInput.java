package util;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Scanner;

/**
 * Small prompt helpers for the menus.
 * Each one re-asks until the input can be read, so callers never get an "invalid" value back.
 * Blank input returns `keep` (the current value when editing). When `keep` is null the field
 * is required, except where noted. Business rules (ranges, dates, status) stay in the services.
 */
public class ConsoleInput {
	
	private ConsoleInput() {
		//prevent instantiation
	}
	
	//text: blank keeps `keep`; required when keep is null
	public static String text(Scanner sc, String prompt, String keep) {
		while(true) {
			System.out.print(prompt);
			String input = sc.nextLine().trim();
			if(!input.isEmpty()) {
				return input;
			}
			if(keep != null) {
				return keep;
			}
			System.out.println("This field is required.");
		}
	}
	
	//optional text: blank keeps `keep` (may be null), "-" clears it
	public static String optionalText(Scanner sc, String prompt, String keep) {
		System.out.print(prompt);
		String input = sc.nextLine().trim();
		if(input.isEmpty()) {
			return keep;
		}
		if(input.equals("-")) {
			return null;
		}
		return input;
	}
	
	public static Integer integer(Scanner sc, String prompt, Integer keep) {
		while(true) {
			System.out.print(prompt);
			String input = sc.nextLine().trim();
			if(input.isEmpty() && keep != null) {
				return keep;
			}
			try {
				return Integer.parseInt(input);
			}
			catch(NumberFormatException e) {
				System.out.println("Please enter a whole number.");
			}
		}
	}
	
	public static BigDecimal decimal(Scanner sc, String prompt, BigDecimal keep) {
		while(true) {
			System.out.print(prompt);
			String input = sc.nextLine().trim();
			if(input.isEmpty() && keep != null) {
				return keep;
			}
			try {
				return new BigDecimal(input);
			}
			catch(NumberFormatException e) {
				System.out.println("Please enter a number, e.g. 85 or 2.50");
			}
		}
	}
	
	public static LocalDate date(Scanner sc, String prompt, LocalDate keep) {
		while(true) {
			System.out.print(prompt);
			String input = sc.nextLine().trim();
			if(input.isEmpty() && keep != null) {
				return keep;
			}
			try {
				return LocalDate.parse(input);
			}
			catch(DateTimeParseException e) {
				System.out.println("Dates must use the format YYYY-MM-DD");
			}
		}
	}
	
	//Y/N confirmation; anything but Y means no
	public static boolean confirm(Scanner sc, String prompt) {
		System.out.print(prompt + " Type Y to confirm: ");
		return sc.nextLine().trim().equalsIgnoreCase("Y");
	}
}
