"""
Compliance reporting service for regulatory audit trail.

Aggregates audit events and generates reports for OCC examination,
SOX compliance, and internal audit review.

Compliance: OCC Heightened Standards (12 CFR 30), SOX Section 404,
BSA/AML reporting requirements.

UNTESTED — no test files exist for this service.
"""

from datetime import datetime, timedelta, timezone
from typing import Optional
from dataclasses import dataclass, field
from enum import Enum


class ReportType(Enum):
    DAILY_TRANSACTION_SUMMARY = "daily_transaction_summary"
    SAR_FLAGGED_TRANSACTIONS = "sar_flagged_transactions"
    VELOCITY_BREACH_REPORT = "velocity_breach_report"
    SANCTIONS_HIT_REPORT = "sanctions_hit_report"
    AUDIT_COVERAGE_REPORT = "audit_coverage_report"
    PII_ACCESS_LOG = "pii_access_log"


class ReportStatus(Enum):
    PENDING = "pending"
    GENERATING = "generating"
    COMPLETED = "completed"
    FAILED = "failed"
    DELIVERED = "delivered"


@dataclass
class ComplianceReport:
    report_id: str
    report_type: ReportType
    status: ReportStatus = ReportStatus.PENDING
    generated_at: Optional[datetime] = None
    period_start: Optional[datetime] = None
    period_end: Optional[datetime] = None
    record_count: int = 0
    findings: list = field(default_factory=list)
    metadata: dict = field(default_factory=dict)


class AuditEventStore:
    """Interface for the audit event data source (Oracle DB in production)."""

    def query_events(
        self,
        event_types: list[str],
        start_time: datetime,
        end_time: datetime,
        account_number: Optional[str] = None,
    ) -> list[dict]:
        raise NotImplementedError

    def count_events(
        self, event_type: str, start_time: datetime, end_time: datetime
    ) -> int:
        raise NotImplementedError


class ReportDeliveryService:
    """Interface for delivering reports to compliance systems."""

    def deliver(self, report: ComplianceReport, format: str = "json") -> bool:
        raise NotImplementedError


class ComplianceReporter:
    def __init__(
        self,
        event_store: AuditEventStore,
        delivery_service: ReportDeliveryService,
    ):
        self.event_store = event_store
        self.delivery_service = delivery_service

    def generate_daily_summary(
        self, report_date: Optional[datetime] = None
    ) -> ComplianceReport:
        """Generate daily transaction summary for OCC review."""
        if report_date is None:
            report_date = datetime.now(timezone.utc) - timedelta(days=1)

        period_start = report_date.replace(hour=0, minute=0, second=0, microsecond=0)
        period_end = period_start + timedelta(days=1)

        report = ComplianceReport(
            report_id=f"DAILY-{period_start.strftime('%Y%m%d')}",
            report_type=ReportType.DAILY_TRANSACTION_SUMMARY,
            period_start=period_start,
            period_end=period_end,
        )

        try:
            report.status = ReportStatus.GENERATING

            # Count transactions by type
            for event_type in [
                "TRANSACTION_APPROVED",
                "TRANSACTION_DECLINED",
                "TRANSACTION_FLAGGED",
            ]:
                count = self.event_store.count_events(
                    event_type, period_start, period_end
                )
                report.metadata[event_type] = count
                report.record_count += count

            # Flag if declined rate exceeds 10%
            total = report.record_count
            declined = report.metadata.get("TRANSACTION_DECLINED", 0)
            if total > 0 and (declined / total) > 0.10:
                report.findings.append(
                    {
                        "severity": "WARNING",
                        "finding": f"Declined transaction rate {declined/total:.1%} exceeds 10% threshold",
                        "recommendation": "Review decline reasons for systemic issues",
                    }
                )

            report.status = ReportStatus.COMPLETED
            report.generated_at = datetime.now(timezone.utc)

        except Exception as e:
            report.status = ReportStatus.FAILED
            report.findings.append(
                {"severity": "CRITICAL", "finding": f"Report generation failed: {str(e)}"}
            )

        return report

    def generate_sar_report(
        self,
        period_start: datetime,
        period_end: datetime,
    ) -> ComplianceReport:
        """Generate Suspicious Activity Report for BSA/AML compliance."""
        report = ComplianceReport(
            report_id=f"SAR-{period_start.strftime('%Y%m%d')}-{period_end.strftime('%Y%m%d')}",
            report_type=ReportType.SAR_FLAGGED_TRANSACTIONS,
            period_start=period_start,
            period_end=period_end,
        )

        try:
            report.status = ReportStatus.GENERATING

            flagged_events = self.event_store.query_events(
                event_types=["TRANSACTION_FLAGGED", "VELOCITY_LIMIT_EXCEEDED"],
                start_time=period_start,
                end_time=period_end,
            )

            report.record_count = len(flagged_events)

            # Categorize findings
            velocity_breaches = [
                e for e in flagged_events if e.get("eventType") == "VELOCITY_LIMIT_EXCEEDED"
            ]
            sar_flags = [
                e for e in flagged_events if e.get("eventType") == "TRANSACTION_FLAGGED"
            ]

            if velocity_breaches:
                report.findings.append(
                    {
                        "severity": "HIGH",
                        "finding": f"{len(velocity_breaches)} velocity limit breaches detected",
                        "accounts_affected": list(
                            set(e.get("accountNumber", "unknown") for e in velocity_breaches)
                        ),
                    }
                )

            if sar_flags:
                report.findings.append(
                    {
                        "severity": "HIGH",
                        "finding": f"{len(sar_flags)} transactions flagged for SAR review",
                        "total_amount": sum(
                            float(e.get("amount", 0)) for e in sar_flags
                        ),
                    }
                )

            report.status = ReportStatus.COMPLETED
            report.generated_at = datetime.now(timezone.utc)

        except Exception as e:
            report.status = ReportStatus.FAILED
            report.findings.append(
                {"severity": "CRITICAL", "finding": f"SAR report generation failed: {str(e)}"}
            )

        return report

    def deliver_report(
        self, report: ComplianceReport, format: str = "json"
    ) -> bool:
        """Deliver a completed report to the compliance system."""
        if report.status != ReportStatus.COMPLETED:
            raise ValueError(
                f"Cannot deliver report in status {report.status.value}. "
                "Only COMPLETED reports can be delivered."
            )

        success = self.delivery_service.deliver(report, format)

        if success:
            report.status = ReportStatus.DELIVERED
        else:
            report.findings.append(
                {
                    "severity": "CRITICAL",
                    "finding": "Report delivery failed — manual intervention required",
                }
            )

        return success
