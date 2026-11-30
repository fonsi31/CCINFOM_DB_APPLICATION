package enums;

public enum DocumentResult {
	PENDING("Pending"),
	ACCEPTED("Accepted"),
	REJECTED("Rejected");
	
	private final String databaseValue;
	
	DocumentResult(String databaseValue){
		this.databaseValue = databaseValue;
	}
	
	public String toDatabaseValue() {
		return databaseValue;
	}
	
	public static DocumentResult fromDatabaseValue(String value) {
		for(DocumentResult result : values()) {
			if(result.databaseValue.equalsIgnoreCase(value)) {
				return result;
			}
		}
		
		throw new IllegalArgumentException("Unknown Document Result: " + value);
	}
}
