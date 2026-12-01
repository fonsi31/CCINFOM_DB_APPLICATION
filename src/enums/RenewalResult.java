package enums;

public enum RenewalResult {
	ELIGIBLE("Eligible"),
	INELIGIBLE("Ineligible");
	
	private final String databaseValue;
	
	RenewalResult(String databaseValue){
		this.databaseValue = databaseValue;
	}
	
	public String toDatabaseValue() {
		return databaseValue;
	}
	
	public static RenewalResult fromDatabaseValue(String value) {
		for(RenewalResult result : values()) {
			if(result.databaseValue.equalsIgnoreCase(value)) {
				return result;
			}
		}
		
		throw new IllegalArgumentException("Unknown Renewal Result: " + value);
	}
}
