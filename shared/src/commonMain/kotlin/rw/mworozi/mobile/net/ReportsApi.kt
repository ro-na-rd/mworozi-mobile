package rw.mworozi.mobile.net

import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLPath

// The reports everyone receives or sends (GET /reports): farmers, vets, associations, RAB and system administrators.
// The server returns only those the signed-in person may see.

/** One page of reports. [box] is MINE, RECEIVED or ALL; [page] counts from 0. */
suspend fun MworoziHttpApi.reports(
    box: String? = null,
    status: String? = null,
    query: String? = null,
    page: Int = 0,
    size: Int = 30,
): ReportsPageDto =
    http.get(url("reports")) {
        box?.let { parameter("box", it) }
        status?.let { parameter("status", it) }
        query?.takeIf { it.isNotBlank() }?.let { parameter("q", it.trim()) }
        parameter("sort", "-period")
        parameter("page", page)
        parameter("size", size)
    }.body()

/** One report; its recipient opening it marks it received. */
suspend fun MworoziHttpApi.report(id: String): ReportDetailDto =
    http.get(url("reports/${id.encodeURLPath()}")).body()

suspend fun MworoziHttpApi.reportTypes(): List<ReportTypeDto> = http.get(url("report-types")).body()

suspend fun MworoziHttpApi.acknowledgeReport(id: String, note: String?): ReportDetailDto =
    http.post(url("reports/${id.encodeURLPath()}/acknowledge")) {
        contentType(ContentType.Application.Json)
        setBody(AcknowledgeReportDto(note?.trim()?.ifBlank { null }))
    }.body()

/** Corrects summary figures by key; [reason] is required and shown to the recipient. */
suspend fun MworoziHttpApi.correctReport(id: String, figures: Map<String, Double>, reason: String): ReportDetailDto =
    http.post(url("reports/${id.encodeURLPath()}/corrections")) {
        contentType(ContentType.Application.Json)
        setBody(CorrectReportDto(figures, reason.trim()))
    }.body()

suspend fun MworoziHttpApi.signReport(id: String): ReportDetailDto =
    http.post(url("reports/${id.encodeURLPath()}/sign")).body()

/** Emails the report as a file ([format] pdf or xlsx) to 1 to 10 addresses. */
suspend fun MworoziHttpApi.emailReport(id: String, to: List<String>, message: String?, format: String): ReportDetailDto =
    http.post(url("reports/${id.encodeURLPath()}/share/email")) {
        contentType(ContentType.Application.Json)
        setBody(EmailReportDto(to, message?.trim()?.ifBlank { null }, format))
    }.body()

/** The report's file as the server makes it: pdf or xlsx on the letterhead, csv the data. */
suspend fun MworoziHttpApi.reportFile(id: String, format: String): ByteArray =
    http.get(url("reports/${id.encodeURLPath()}/download")) { parameter("format", format) }.body()
