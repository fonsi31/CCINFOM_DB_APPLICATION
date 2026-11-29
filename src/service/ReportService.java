
package service;

import dao.ReportDAO;
import dao.ReportDAO.ApplicantParticipationRow;
import dao.ReportDAO.OfferingApplicationsRow;
import dao.ReportDAO.EvaluationSummaryRow;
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
	
}
