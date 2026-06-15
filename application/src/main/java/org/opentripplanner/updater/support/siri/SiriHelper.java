package org.opentripplanner.updater.support.siri;

import jakarta.xml.bind.JAXBException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.stream.XMLStreamException;
import org.entur.siri21.util.SiriXml;
import uk.org.siri.siri21.EstimatedTimetableRequestStructure;
import uk.org.siri.siri21.MessageQualifierStructure;
import uk.org.siri.siri21.RequestorRef;
import uk.org.siri.siri21.ServiceRequest;
import uk.org.siri.siri21.Siri;
import uk.org.siri.siri21.SituationExchangeRequestStructure;

public class SiriHelper {

  /**
   * Default time zone applied to SIRI date/time values that carry no UTC offset. The Italian SIRI
   * profile (§4.1 "Formato Data/ora") permits omitting the offset and, when omitted, mandates
   * interpreting the instant as Italian local time (DST-aware) — explicitly NOT UTC. Configurable
   * via {@code -Dotp.siri.defaultZone} for non-Italian deployments.
   */
  private static final ZoneId SIRI_DEFAULT_ZONE = ZoneId.of(
    System.getProperty("otp.siri.defaultZone", "Europe/Rome")
  );

  /**
   * Matches an ISO local date-time that is wrapped directly by {@code >}…{@code <}, i.e. has no
   * trailing UTC offset or {@code Z}. Values that already carry a zone are not matched and pass
   * through untouched, so profile-compliant feeds are unaffected.
   */
  private static final Pattern ZONELESS_DATETIME = Pattern.compile(
    ">(\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(?:\\.\\d+)?)<"
  );

  public static Siri unmarshal(InputStream is) throws JAXBException, XMLStreamException {
    byte[] raw;
    try {
      raw = is.readAllBytes();
    } catch (IOException e) {
      throw new XMLStreamException("Failed to read SIRI input stream", e);
    }
    String normalized = normalizeZonelessDateTimes(new String(raw, StandardCharsets.UTF_8));
    return SiriXml.parseXml(new ByteArrayInputStream(normalized.getBytes(StandardCharsets.UTF_8)));
  }

  /**
   * Re-stamp SIRI date/time values that omit a UTC offset with the correct {@link #SIRI_DEFAULT_ZONE}
   * offset (DST-aware) before JAXB unmarshalling. Without this, the org.entur model parses
   * zone-less values as UTC, shifting every realtime time by the CET/CEST offset (e.g. +2h in
   * summer) and corrupting computed delays. Values already bearing an offset or {@code Z} are left
   * unchanged.
   */
  static String normalizeZonelessDateTimes(String xml) {
    Matcher m = ZONELESS_DATETIME.matcher(xml);
    StringBuilder sb = new StringBuilder(xml.length() + 64);
    while (m.find()) {
      String local = m.group(1);
      ZoneOffset offset = SIRI_DEFAULT_ZONE.getRules().getOffset(LocalDateTime.parse(local));
      m.appendReplacement(sb, Matcher.quoteReplacement(">" + local + offset + "<"));
    }
    m.appendTail(sb);
    return sb.toString();
  }

  public static String createSXServiceRequestAsXml(String requestorRef) throws JAXBException {
    Siri request = createSXServiceRequest(requestorRef);
    return SiriXml.toXml(request);
  }

  public static String createETServiceRequestAsXml(String requestorRef, Duration previewInterval)
    throws JAXBException {
    Siri request = createETServiceRequest(requestorRef, previewInterval);
    return SiriXml.toXml(request);
  }

  private static Siri createSiriObject() {
    Siri request = new Siri();
    request.setVersion("2.0");

    return request;
  }

  private static Siri createSXServiceRequest(String requestorRefValue) {
    Siri request = createSiriObject();

    ServiceRequest serviceRequest = new ServiceRequest();
    serviceRequest.setRequestTimestamp(ZonedDateTime.now());

    RequestorRef requestorRef = new RequestorRef();
    requestorRef.setValue(requestorRefValue);
    serviceRequest.setRequestorRef(requestorRef);

    SituationExchangeRequestStructure sxRequest = new SituationExchangeRequestStructure();
    sxRequest.setRequestTimestamp(ZonedDateTime.now());
    sxRequest.setVersion("2.0");

    MessageQualifierStructure messageIdentifier = new MessageQualifierStructure();
    messageIdentifier.setValue(UUID.randomUUID().toString());

    sxRequest.setMessageIdentifier(messageIdentifier);
    serviceRequest.getSituationExchangeRequests().add(sxRequest);

    request.setServiceRequest(serviceRequest);

    return request;
  }

  private static Siri createETServiceRequest(String requestorRefValue, Duration previewInterval) {
    Siri request = createSiriObject();

    ServiceRequest serviceRequest = new ServiceRequest();
    serviceRequest.setRequestTimestamp(ZonedDateTime.now());

    RequestorRef requestorRef = new RequestorRef();
    requestorRef.setValue(requestorRefValue);
    serviceRequest.setRequestorRef(requestorRef);

    EstimatedTimetableRequestStructure etRequest = new EstimatedTimetableRequestStructure();
    etRequest.setRequestTimestamp(ZonedDateTime.now());
    etRequest.setVersion("2.0");

    if (previewInterval != null) {
      etRequest.setPreviewInterval(previewInterval);
    }

    MessageQualifierStructure messageIdentifier = new MessageQualifierStructure();
    messageIdentifier.setValue(UUID.randomUUID().toString());

    etRequest.setMessageIdentifier(messageIdentifier);
    serviceRequest.getEstimatedTimetableRequests().add(etRequest);

    request.setServiceRequest(serviceRequest);

    return request;
  }
}
