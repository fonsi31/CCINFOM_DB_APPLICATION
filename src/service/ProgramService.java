package service;
import dao.*;
import enums.ProgramType;
import model.*;
import java.sql.*;
import java.util.ArrayList;
import java.math.BigDecimal;

public class ProgramService {
	private ProgramDAO programDAO;
	
	public ProgramService(ProgramDAO programDAO) {
		this.programDAO = programDAO;
	}
	
	public ProgramModel getProgByProgCode(String progcode) throws SQLException{
		ProgramModel prog =  programDAO.retrieveProg(progcode);
		return prog;
	}
	
	public ArrayList<ProgramModel> getAllPrograms() throws SQLException{
		return programDAO.retrieveAllPrograms();
	}
	
	public ArrayList<ProgramModel> getProgramsBy(int mode, String identifier) throws SQLException{
		
		if(identifier == null || identifier.trim().isEmpty()) {
			throw new IllegalArgumentException("Search value cannot be empty");
		}
		
		identifier = identifier.trim();
		String query;
		
		switch(mode) {
		
		case 1: //by progcode
			query = ProgramDAO.BASE_SELECT + """
					WHERE p.progcode = ?
					ORDER BY p.progcode
					""";
			break;
			
		case 2: //by progname (partial match)
			query = ProgramDAO.BASE_SELECT + """
					WHERE p.progname LIKE ?
					ORDER BY p.progname
					""";
			identifier = "%" + identifier + "%";
			break;
			
		case 3: //by agencode
			query = ProgramDAO.BASE_SELECT + """
					WHERE p.agencode = ?
					ORDER BY p.progcode
					""";
			break;
			
		case 4: //by agency name (partial match)
			query = ProgramDAO.BASE_SELECT + """
					WHERE a.agenname LIKE ?
					ORDER BY p.progcode
					""";
			identifier = "%" + identifier + "%";
			break;
			
		case 5: //by progtype (accepts "First Award", "FirstAward", "Renewal")
			//fromDatabaseValue throws IllegalArgumentException for an unknown type
			ProgramType progtype = ProgramType.fromDatabaseValue(identifier.replace(" ", ""));
			identifier = progtype.toDatabaseValue();
			
			query = ProgramDAO.BASE_SELECT + """
					WHERE p.progtype = ?
					ORDER BY p.progcode
					""";
			break;
			
		case 6: //by active status (1 = active, 0 = inactive)
			if(!identifier.equals("1") && !identifier.equals("0")) {
				throw new IllegalArgumentException("Active status must be 1 or 0");
			}
			
			query = ProgramDAO.BASE_SELECT + """
					WHERE p.active = ?
					ORDER BY p.progcode
					""";
			break;
			
		default:
			throw new IllegalArgumentException("Invalid Search mode!");
		}
		
		return this.programDAO.getProgramsBy(query, identifier);
	}
	
	//saved name of an agency, or null when the code doesn't exist (for the menus)
	public String getAgencyName(String agencode) throws SQLException{
		if(agencode == null || agencode.trim().isEmpty()) {
			return null;
		}
		return this.programDAO.getAgencyName(agencode.trim());
	}
	
	//---------------------------------------------------------------------------------
	// Create
	//---------------------------------------------------------------------------------
	
	/*
	 * Creates a program with its model's thresholds; active defaults to 1 and revno to 1.
	 * FirstAward needs entrymin (0-100) and incomecp (>= 0); Renewal needs minunits (> 0)
	 * and maxgpa (1-5). The other model's values must be left null.
	 * Agency: if agencode exists, agenname may be blank but must match the saved name if given
	 * (one current name per agency code). If agencode is new, agenname is required and the
	 * agency is created together with the program.
	 */
	public void createProgram(String progcode, String progname, String agencode, String agenname,
			ProgramType progtype, BigDecimal entrymin, BigDecimal incomecp,
			Integer minunits, BigDecimal maxgpa) throws SQLException{
		
		progcode = this.requiredText(progcode, "Program code", 12);
		progname = this.requiredText(progname, "Program name", 120);
		agencode = this.requiredText(agencode, "Agency code", 8);
		
		if(progtype == null) {
			throw new IllegalArgumentException("Program model (FirstAward or Renewal) is required");
		}
		this.validateThresholds(progtype, entrymin, incomecp, minunits, maxgpa);
		
		//checked here for a clear message; the primary key still guards two staff saving at once
		if(this.programDAO.retrieveProg(progcode) != null) {
			throw new IllegalArgumentException("Program code " + progcode + " already exists");
		}
		
		String newAgencyName = this.resolveAgency(agencode, agenname, true);
		
		ProgramModel program = new ProgramModel(progcode, progname, agencode, progtype,
				entrymin, incomecp, minunits, maxgpa, 1, 1);
		
		try {
			this.programDAO.insertProgram(program, newAgencyName);
		}
		catch(SQLIntegrityConstraintViolationException e) {
			throw new IllegalArgumentException(
					"Program code " + progcode + " (or agency " + agencode + ") was just created by another user");
		}
	}
	
	//---------------------------------------------------------------------------------
	// Update
	//---------------------------------------------------------------------------------
	
	/*
	 * program: the program the user loaded (its revno guards against stale edits).
	 * progcode is protected. The menu passes the current value for anything unchanged.
	 * Model change: blocked once the program has offerings.
	 * Threshold change: blocked while any application under the program is Submitted or Evaluated.
	 * Agency: must be an existing agency code (agency names are not changed here).
	 */
	public void updateProgram(ProgramModel program, String progname, String agencode,
			ProgramType progtype, BigDecimal entrymin, BigDecimal incomecp,
			Integer minunits, BigDecimal maxgpa) throws SQLException{
		
		if(program == null) {
			throw new IllegalArgumentException("No program supplied");
		}
		
		progname = this.requiredText(progname, "Program name", 120);
		agencode = this.requiredText(agencode, "Agency code", 8);
		
		if(progtype == null) {
			throw new IllegalArgumentException("Program model (FirstAward or Renewal) is required");
		}
		this.validateThresholds(progtype, entrymin, incomecp, minunits, maxgpa);
		
		this.resolveAgency(agencode, null, false);
		
		boolean typeChanged = progtype != program.getProgtype();
		boolean thresholdsChanged = typeChanged
				|| !sameDecimal(entrymin, program.getEntrymin())
				|| !sameDecimal(incomecp, program.getIncomecp())
				|| !java.util.Objects.equals(minunits, program.getMinunits())
				|| !sameDecimal(maxgpa, program.getMaxgpa());
		
		ProgramModel updated = new ProgramModel(program.getProgcode(), progname, agencode, progtype,
				entrymin, incomecp, minunits, maxgpa, program.isActive(), program.getRevno());
		
		if(!this.programDAO.updateProgram(updated, typeChanged, thresholdsChanged)) {
			throw new IllegalStateException("Program was changed or deleted by another user. Please reload");
		}
	}
	
	//activation: 1 = active, 0 = inactive. Inactive programs can't get new offerings or open them;
	//existing offerings and their applications continue normally.
	public void setActive(ProgramModel program, int active) throws SQLException{
		if(program == null) {
			throw new IllegalArgumentException("No program supplied");
		}
		if(active != 0 && active != 1) {
			throw new IllegalArgumentException("Active must be 1 or 0");
		}
		if(program.isActive() == active) {
			throw new IllegalArgumentException(
					"Program is already " + (active == 1 ? "active" : "inactive"));
		}
		
		if(!this.programDAO.setActive(program.getProgcode(), program.getRevno(), active)) {
			throw new IllegalStateException("Program was changed or deleted by another user. Please reload");
		}
	}
	
	//---------------------------------------------------------------------------------
	// Delete
	//---------------------------------------------------------------------------------
	
	//only a program without offerings (an erroneous entry); its thresholds row goes with it
	public void deleteProgram(ProgramModel program) throws SQLException{
		if(program == null) {
			throw new IllegalArgumentException("No program supplied");
		}
		
		boolean success;
		try {
			success = this.programDAO.deleteProgram(program.getProgcode(), program.getRevno());
		}
		catch(SQLIntegrityConstraintViolationException e) {
			//an offering was created at the same moment
			throw new IllegalArgumentException("Cannot delete: the program has offerings");
		}
		
		if(!success) {
			throw new IllegalStateException("Program was changed or deleted by another user. Please reload");
		}
	}
	
	//---------------------------------------------------------------------------------
	// Helpers
	//---------------------------------------------------------------------------------
	
	//FirstAward: entrymin 0-100, incomecp >= 0; Renewal: minunits > 0, maxgpa 1-5.
	//The other model's values must be null (one subtype row per program).
	private void validateThresholds(ProgramType progtype, BigDecimal entrymin, BigDecimal incomecp,
			Integer minunits, BigDecimal maxgpa) {
		
		if(progtype == ProgramType.FIRSTAWARD) {
			if(entrymin == null || incomecp == null) {
				throw new IllegalArgumentException(
						"FirstAward programs need a minimum entry average and an income ceiling");
			}
			if(minunits != null || maxgpa != null) {
				throw new IllegalArgumentException(
						"FirstAward programs don't use minimum units or maximum GPA");
			}
			if(entrymin.compareTo(BigDecimal.ZERO) < 0 || entrymin.compareTo(new BigDecimal("100")) > 0) {
				throw new IllegalArgumentException("Minimum entry average must be between 0 and 100");
			}
			if(incomecp.compareTo(BigDecimal.ZERO) < 0) {
				throw new IllegalArgumentException("Income ceiling can't be negative");
			}
			if(incomecp.compareTo(new BigDecimal("9999999999.99")) > 0) {
				throw new IllegalArgumentException("Income ceiling is too large");
			}
			this.maxTwoDecimals(entrymin, "Minimum entry average");
			this.maxTwoDecimals(incomecp, "Income ceiling");
		}
		else {
			if(minunits == null || maxgpa == null) {
				throw new IllegalArgumentException(
						"Renewal programs need minimum units and a maximum GPA");
			}
			if(entrymin != null || incomecp != null) {
				throw new IllegalArgumentException(
						"Renewal programs don't use a minimum entry average or income ceiling");
			}
			if(minunits <= 0) {
				throw new IllegalArgumentException("Minimum units must be greater than 0");
			}
			if(minunits > 65535) {
				throw new IllegalArgumentException("Minimum units value is too large");
			}
			if(maxgpa.compareTo(BigDecimal.ONE) < 0 || maxgpa.compareTo(new BigDecimal("5")) > 0) {
				throw new IllegalArgumentException("Maximum GPA must be between 1.00 and 5.00");
			}
			this.maxTwoDecimals(maxgpa, "Maximum GPA");
		}
	}
	
	/*
	 * Agency rules. Returns the name to create a NEW agency with, or null when the agency exists.
	 * Existing code: a given name must match the saved one (one current name per agency code).
	 * New code: only allowed when allowNew, and the name is then required.
	 */
	private String resolveAgency(String agencode, String agenname, boolean allowNew) throws SQLException{
		String savedName = this.programDAO.getAgencyName(agencode);
		
		if(agenname != null && agenname.trim().isEmpty()) {
			agenname = null;
		}
		
		if(savedName != null) {
			if(agenname != null && !agenname.trim().equalsIgnoreCase(savedName)) {
				throw new IllegalArgumentException("Agency " + agencode + " is already named \"" + savedName
						+ "\". Leave the name blank or use the saved name");
			}
			return null;
		}
		
		if(!allowNew) {
			throw new IllegalArgumentException("Agency " + agencode + " doesn't exist");
		}
		if(agenname == null) {
			throw new IllegalArgumentException("Agency " + agencode + " is new: its name is required");
		}
		return this.requiredText(agenname, "Agency name", 120);
	}
	
	private void maxTwoDecimals(BigDecimal value, String field) {
		if(value.stripTrailingZeros().scale() > 2) {
			throw new IllegalArgumentException(field + " can have at most 2 decimal places");
		}
	}
	
	//2.5 and 2.50 are the same threshold
	private static boolean sameDecimal(BigDecimal a, BigDecimal b) {
		if(a == null || b == null) {
			return a == b;
		}
		return a.compareTo(b) == 0;
	}
	
	private String requiredText(String value, String field, int max) {
		if(value == null || value.trim().isEmpty()) {
			throw new IllegalArgumentException(field + " is required");
		}
		value = value.trim();
		if(value.length() > max) {
			throw new IllegalArgumentException(field + " can't be more than " + max + " characters");
		}
		return value;
	}
}
