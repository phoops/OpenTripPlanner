package org.opentripplanner.updater.support.siri;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SiriHelperTest {

  /**
   * Per the Italian SIRI profile §4.1, a zone-less date/time is Italian local time. Summer dates
   * must be re-stamped with the CEST offset (+02:00).
   */
  @Test
  void zonelessSummerTimeGetsCestOffset() {
    assertEquals(
      "<AimedArrivalTime>2026-06-15T10:40:36+02:00</AimedArrivalTime>",
      SiriHelper.normalizeZonelessDateTimes(
        "<AimedArrivalTime>2026-06-15T10:40:36</AimedArrivalTime>"
      )
    );
  }

  /** Winter dates must be re-stamped with the CET offset (+01:00). */
  @Test
  void zonelessWinterTimeGetsCetOffset() {
    assertEquals(
      "<RecordedAtTime>2020-12-01T19:00:00+01:00</RecordedAtTime>",
      SiriHelper.normalizeZonelessDateTimes("<RecordedAtTime>2020-12-01T19:00:00</RecordedAtTime>")
    );
  }

  /** Fractional seconds are preserved and the offset still appended. */
  @Test
  void zonelessFractionalSecondsPreserved() {
    assertEquals(
      "<RecordedAtTime>2026-06-15T10:52:00.687+02:00</RecordedAtTime>",
      SiriHelper.normalizeZonelessDateTimes(
        "<RecordedAtTime>2026-06-15T10:52:00.687</RecordedAtTime>"
      )
    );
  }

  /** A value that already carries an offset is left untouched (profile-compliant feeds unaffected). */
  @Test
  void valueWithOffsetIsUnchanged() {
    String xml = "<ResponseTimestamp>2026-06-15T10:54:40.017+02:00</ResponseTimestamp>";
    assertEquals(xml, SiriHelper.normalizeZonelessDateTimes(xml));
  }

  /** A value already in UTC ('Z') is left untouched. */
  @Test
  void valueWithZuluIsUnchanged() {
    String xml = "<ResponseTimestamp>2026-06-15T08:54:40Z</ResponseTimestamp>";
    assertEquals(xml, SiriHelper.normalizeZonelessDateTimes(xml));
  }

  /** Date-only and time-only values are not instants and must not be altered. */
  @Test
  void dateOnlyAndTimeOnlyAreUnchanged() {
    String xml = "<Date>2021-01-04</Date><Time>14:14:00</Time>";
    assertEquals(xml, SiriHelper.normalizeZonelessDateTimes(xml));
  }

  /** Multiple zone-less values in one document are all normalized. */
  @Test
  void multipleValuesAllNormalized() {
    String in =
      "<AimedArrivalTime>2026-06-15T10:40:36</AimedArrivalTime>" +
      "<ExpectedArrivalTime>2026-06-15T10:43:42</ExpectedArrivalTime>";
    String out =
      "<AimedArrivalTime>2026-06-15T10:40:36+02:00</AimedArrivalTime>" +
      "<ExpectedArrivalTime>2026-06-15T10:43:42+02:00</ExpectedArrivalTime>";
    assertEquals(out, SiriHelper.normalizeZonelessDateTimes(in));
  }
}
