
package service;

import dao.ReportDAO;
import dao.ReportDAO.ApplicantParticipationRow;
import dao.ReportDAO.OfferingApplicationsRow;
import dao.ReportDAO.EvaluationSummaryRow;
import dao.ReportDAO.DocumentVerificationRow;
import java.time.LocalDate;
import java.sql.SQLException;
import java.util.ArrayList;

public class ReportService {

    private ReportDAO reportDAO;

    public ReportService(ReportDAO reportDAO) {
        this.reportDAO = reportDAO;
    }

    public ArrayList<ApplicantParticipationRow> getApplicantSubmissionParticipation(int year) throws SQLException {

        if (year < 1900 || year > 9998) {
            throw new IllegalArgumentException("Invalid reporting year.");
        }

        return reportDAO.getApplicantSubmissionParticipation(year);
    }
	
	public ArrayList<OfferingApplicationsRow> getApplicationsReceivedByOffering(int year) throws SQLException {

		if (year < 1900 || year > 9998) {
			throw new IllegalArgumentException("Invalid reporting year.");
		}

		return reportDAO.getApplicationsReceivedByOffering(year);
	}		


    // Validates evaluation report filters before retrieving database results
	// - start, end must not be null
	// - the minimum count cannot be negative
	// - if the program code, model, or status is null
	// - if the program's status is not any of the enum'd statuses 
    public ArrayList<EvaluationSummaryRow> getApplicationEvaluationSummary(
            LocalDate start, LocalDate end, String programCode,
            String model, String status, int minimum) throws SQLException {

        if (start == null || end == null || start.isAfter(end)) {
            throw new IllegalArgumentException("Invalid reporting period.");
        }

        if (minimum < 0) {
            throw new IllegalArgumentException("Minimum count cannot be negative.");
        }

        programCode = programCode == null ? "" : programCode.trim();
        model = model == null || model.isBlank() ? "All" : model.trim();
        status = status == null || status.isBlank() ? "All" : status.trim();

        if (!model.equals("All") &&
            !model.equals("FirstAward") &&
            !model.equals("Renewal")) {
            throw new IllegalArgumentException("Invalid program model.");
        }

        if (!status.equals("All") &&
            !status.equals("Submitted") &&
            !status.equals("Evaluated") &&
            !status.equals("Approved") &&
            !status.equals("Rejected") &&
            !status.equals("Withdrawn")) {
            throw new IllegalArgumentException("Invalid application status.");
        }

        return reportDAO.getApplicationEvaluationSummary(
            start, end, programCode, model, status, minimum);
    }	
	

    // Validates document report filters before retrieving database results
	// - start, end must not be null
	// - the minimum count cannot be negative
	// - if the category, result, or applciation reference is null
	// - validate all correct categories as an option
    public ArrayList<DocumentVerificationRow> getDocumentSubmissionsByVerificationResult(
            LocalDate start, LocalDate end, String category,
            String result, String applicationRef, int minimum) throws SQLException {

        if (start == null || end == null || start.isAfter(end)) {
            throw new IllegalArgumentException("Invalid reporting period.");
        }

        if (minimum < 0) {
            throw new IllegalArgumentException("Minimum count cannot be negative.");
        }

        category = category == null || category.isBlank() ? "All" : category.trim();
        result = result == null || result.isBlank() ? "All" : result.trim();
        applicationRef = applicationRef == null ? "" : applicationRef.trim();

        String[] categories = {"All", "Identity", "Grades", "Income", "Enrollment"};
        String[] results = {"All", "Pending", "Accepted", "Rejected"};

        boolean validCategory = false;
        boolean validResult = false;

        for (String option : categories) {
            if (option.equalsIgnoreCase(category)) {
                category = option;
                validCategory = true;
                break;
            }
        }

        for (String option : results) {
            if (option.equalsIgnoreCase(result)) {
                result = option;
                validResult = true;
                break;
            }
        }

        if (!validCategory) {
            throw new IllegalArgumentException("Invalid document category.");
        }

        if (!validResult) {
            throw new IllegalArgumentException("Invalid verification result.");
        }

        return reportDAO.getDocumentSubmissionsByVerificationResult(
            start, end, category, result, applicationRef, minimum);
    }	
}
