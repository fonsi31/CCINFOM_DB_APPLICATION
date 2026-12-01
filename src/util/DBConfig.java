package util;

import java.io.Console;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.Properties;
import java.util.Scanner;

/**
 * Database connection settings, read from db.properties in the project root
 * (the working directory when the program runs).
 *
 * db.properties is git-ignored, so each person keeps their own settings and no
 * password is committed. Copy db.properties.example to create it.
 *
 *   db.url=jdbc:mysql://localhost:3306/g08_scholapp
 *   db.user=root
 *   db.password=
 *
 * Missing file or missing keys fall back to the defaults below.
 * A blank password is asked for at startup.
 */
public class DBConfig {

	private static final String FILE = "db.properties";
	private static final String DEFAULT_URL = "jdbc:mysql://localhost:3306/g08_scholapp";
	private static final String DEFAULT_USER = "root";

	private final String url;
	private final String user;
	private final String password;

	//only created through load()
	private DBConfig(String url, String user, String password) {
		this.url = url;
		this.user = user;
		this.password = password;
	}

	public static DBConfig load(Scanner sc) {
		Properties props = new Properties();

		try(FileInputStream in = new FileInputStream(FILE)) {
			props.load(in);
		}
		catch(FileNotFoundException e) {
			System.out.println("No " + FILE + " found in the project folder; using default connection settings.");
		}
		catch(IOException e) {
			System.out.println("Could not read " + FILE + " (" + e.getMessage() + "); using default connection settings.");
		}

		String url = props.getProperty("db.url", DEFAULT_URL).trim();
		String user = props.getProperty("db.user", DEFAULT_USER).trim();
		String password = props.getProperty("db.password", "");	//not trimmed: spaces can be part of a password

		if(url.isEmpty()) {
			url = DEFAULT_URL;
		}
		if(user.isEmpty()) {
			user = DEFAULT_USER;
		}

		if(password.isEmpty()) {
			password = askPassword(sc, user);
		}

		return new DBConfig(url, user, password);
	}

	//hidden typing in a real terminal; System.console() is null inside Eclipse, so fall back to the Scanner there
	private static String askPassword(Scanner sc, String user) {
		String prompt = "MySQL password for " + user + ": ";
		Console console = System.console();

		if(console != null) {
			char[] typed = console.readPassword(prompt);
			return typed == null ? "" : new String(typed);
		}

		System.out.print(prompt);
		return sc.nextLine();
	}

	public String getUrl() {
		return url;
	}

	public String getUser() {
		return user;
	}

	public String getPassword() {
		return password;
	}
}
