package enums;

public enum DocType {
	IDENTITY("Identity"),
	GRADES("Grades"),
	INCOME("Income"),
	ENROLLMENT("Enrollment");
	
	private final String databaseValue;
	
	DocType(String databaseValue){
		this.databaseValue = databaseValue;
	}
	
	public String toDatabaseValue() {
		return databaseValue;
	}
	
	public static DocType fromDatabaseValue(String value) {
		for(DocType type : values()) {
			if(type.databaseValue.equalsIgnoreCase(value)) {
				return type;
			}
		}
		
		throw new IllegalArgumentException("Unknown Document Type: " + value);
	}
}
