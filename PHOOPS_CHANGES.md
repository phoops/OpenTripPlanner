# Phoops Fork Changes

This file documents all changes made on the `upgrade/otp-2.9.0` branch relative to the
upstream `v2.9.0` tag. For each change, the rationale, affected files, and upstream
eligibility are noted.

> **Upgrade note (OTP 2.8.1 → 2.9.0):** these patches were rebased from the original
> `otp-2.8.1_phoops` branch onto upstream **OTP 2.9.0**, which requires **Java 25**. Sections 1–13
> are the original NeTEx/SIRI mapping fixes (adapted to 2.9.0 APIs); sections 14–16 are the SIRI-ET
> real-time tolerance and timezone fixes; section 17 lists the mechanical 2.9.0 API adaptations.

---

## 1. Stop code mapping from NeTEx `PublicCode`

**Files:**
- `application/src/main/java/org/opentripplanner/netex/mapping/StationMapper.java`
- `application/src/main/java/org/opentripplanner/netex/mapping/QuayMapper.java`

**Problem:** The `code` field on OTP `Station` and `RegularStop` was never populated when
importing NeTEx data. The Italian NeTEx profile (EPIP) stores the stop code in
`StopPlace/PublicCode`. This field is exposed through the GTFS GraphQL API as `stop.code`
and is consumed by downstream services (e.g. Ganesha).

**Fix:**
- `StationMapper`: added `.withCode(stopPlace.getPublicCode())` when building a `Station`
  from a `StopPlace`.
- `QuayMapper`: added `.withCode(parentStation.getCode())` so child `RegularStop` instances
  inherit the code from their parent station (Italian profile has one quay per stop place;
  the code lives on the station).

**Upstream eligibility:** YES — this is a generic NeTEx feature, not Italian-specific.
`PublicCode` is the standard NeTEx field for a human-readable stop identifier. Should be
proposed as a PR to upstream OTP.

---

## 2. Route description mapping from NeTEx `Line/Description`

**File:** `application/src/main/java/org/opentripplanner/netex/mapping/RouteMapper.java`

**Problem:** The `desc` field on OTP `Route` was never set during NeTEx import, resulting
in an empty string in the GTFS GraphQL API's `route.desc`. The Italian NeTEx feed provides
a human-readable route description in `Line/Description` (e.g. `T1 piazza Dalmazia -
Calenzano centro`).

**Fix:** Added null-safe mapping of `line.getDescription().getValue()` →
`builder.withDescription(...)`.

**Upstream eligibility:** YES — `Line/Description` is standard NeTEx. This is a missing
feature in upstream OTP.

---

## 3. Route URL mapping from NeTEx `Line/Url`

**File:** `application/src/main/java/org/opentripplanner/netex/mapping/RouteMapper.java`

**Problem:** The `url` field on OTP `Route` was never set during NeTEx import.

**Fix:** Added null-safe mapping of `line.getUrl()` → `builder.withUrl(...)`.

**Upstream eligibility:** YES — standard NeTEx field, missing feature in upstream OTP.

---

## 4. GTFS route type derivation from `TransitMode`

**File:** `application/src/main/java/org/opentripplanner/netex/mapping/RouteMapper.java`

**Problem:** When OTP's GTFS GraphQL API serves routes imported from NeTEx, the `type`
field (integer GTFS route type) was always `-1` because `RouteBuilder.withGtfsType()` was
never called during NeTEx import. GTFS import sets this field explicitly; NeTEx import did
not.

**Fix:** After resolving the `TransitMode`, call `builder.withGtfsType(gtfsRouteTypeFromMode(...))`.
Added a private helper `gtfsRouteTypeFromMode(TransitMode)` mapping OTP modes to GTFS
extended route type integers per the GTFS specification:

| `TransitMode` | GTFS type |
|---|---|
| `TRAM` | 0 |
| `SUBWAY` | 1 |
| `RAIL`, `COACH` | 2 |
| `BUS` | 3 |
| `FERRY` | 4 |
| `CABLE_CAR` | 5 |
| `GONDOLA` | 6 |
| `FUNICULAR` | 7 |
| `TROLLEYBUS` | 11 |
| `MONORAIL` | 12 |

**Upstream eligibility:** YES — this is an OTP bug affecting any NeTEx feed served through
the GTFS GraphQL API. Not Italian-specific. Should be proposed as a bug-fix PR to upstream.

---

## 5. Null-safe `TransportMode` handling with BUS fallback

**File:** `application/src/main/java/org/opentripplanner/netex/mapping/RouteMapper.java`

**Problem:** The original code called `line.getTransportMode()` directly in two places
without null checks:
1. Passing it to `transportModeMapper.map()` — would throw NPE if `TransportMode` is absent.
2. Calling `.equals(WATER)` on the result — would throw NPE for null.

The Italian NeTEx feed from Autolinee Toscane omits `TransportMode` on all `Line` elements
(a feed noncompliance — see `netex_noncompliance_report.md` in otp-test repo). Without this
fix, OTP would fail to import all 91 lines.

**Fix:**
- Replaced direct `line.getTransportMode()` pass-through with a null-coalescing expression
  that defaults to `BUS` when the field is absent.
- Changed `line.getTransportMode().equals(WATER)` to the null-safe
  `WATER.equals(line.getTransportMode())`.

**Upstream eligibility:** PARTIAL — the null-safe `.equals()` flip is a straightforward
bug fix suitable for upstream. The BUS default is a workaround for a feed noncompliance;
upstream OTP may prefer to log a warning and skip the line instead.

---

## 6. SIRI real-time trip update adapter fixes

**File:** `application/src/main/java/org/opentripplanner/updater/trip/siri/SiriRealTimeTripUpdateAdapter.java`

**Problem:** Various fixes to support SIRI real-time updates with Italian NeTEx data.

**Upstream eligibility:** TBD — review needed before proposing upstream.

---

## 7. `ServiceJourneyInfo` improvements

**File:** `application/src/main/java/org/opentripplanner/netex/support/ServiceJourneyInfo.java`

**Problem:** Improvements to how service journey information is extracted during NeTEx import.

**Upstream eligibility:** TBD — review needed before proposing upstream.

---

## 8. HTTP client factory fix

**File:** `application/src/main/java/org/opentripplanner/framework/io/OtpHttpClientFactory.java`

**Problem:** Minor fix to HTTP client configuration.

**Upstream eligibility:** TBD — review needed before proposing upstream.

---

## 9. `directionId` mapping from NeTEx `ServiceJourneyPattern/DirectionType`

**File:** `application/src/main/java/org/opentripplanner/netex/mapping/TripMapper.java`

**Problem:** `directionId` was always `null` (UNKNOWN / `-1`) for NeTEx-sourced trips.
`TripMapper.resolveDirectionType()` looked up `DirectionType` via
`JourneyPattern → RouteRef → Route.getDirectionType()`. The Italian NeTEx profile (EPIP)
uses an inline `<RouteView>` on `ServiceJourneyPattern` instead of a `<RouteRef>`, so
`journeyPattern.getRouteRef()` is always `null` and the lookup returned nothing.

The `DirectionType` element (`inbound` / `outbound`) is present directly on the
`ServiceJourneyPattern` itself and is accessible via
`JourneyPattern_VersionStructure.getDirectionType()`.

**Fix:** Added a fallback in `resolveDirectionType()`: when the NeTEx Route lookup fails
(returns `null`), look up the `JourneyPattern` by its ref and return
`journeyPattern.getDirectionType()` if present.

**Upstream eligibility:** YES — using `RouteView` instead of `RouteRef` is a valid NeTEx
pattern; the fallback is generic and should work for any NeTEx feed.

---

## 10. `tripHeadsign` mapping from NeTEx `ServiceJourneyPattern/DirectionView`

**File:** `application/src/main/java/org/opentripplanner/netex/mapping/TripPatternMapper.java`

**Problem:** `tripHeadsign` was always empty for NeTEx-sourced trips.
`TripPatternMapper.findTripHeadsign()` resolved the headsign via a `DestinationDisplayRef`
on the first `StopPointInJourneyPattern`. The Italian NeTEx profile does not use
per-stop `DestinationDisplayRef` elements; instead the destination name is stored in
`<DirectionView><Name>` at the `ServiceJourneyPattern` level.

**Fix:** After `stopTimesMapper.findTripHeadsign()` returns `null` (no per-stop ref found),
fall back to `journeyPattern.getDirectionView().getName()` using the existing
`MultilingualStringMapper.nullableValueOf()` helper.

**Upstream eligibility:** YES — `DirectionView` on `JourneyPattern` is standard NeTEx.
This is a missing fallback in upstream OTP that affects any feed using pattern-level
direction names instead of per-stop `DestinationDisplay` references.

---

## 11. `tripShortName` mapping from NeTEx `ServiceJourney/PrivateCode`

**File:** `application/src/main/java/org/opentripplanner/netex/mapping/TripMapper.java`

**Problem:** `tripShortName` was always empty for NeTEx-sourced trips. OTP reads
`ServiceJourney/PublicCode` for this field, but the Italian NeTEx profile (EPIP) stores
the human-readable UFI trip number (e.g. `70020605`) in `<PrivateCode>` instead of
`<PublicCode>`.

**Fix:** Added a fallback in `TripMapper`: if `serviceJourney.getPublicCode()` is `null`,
use `serviceJourney.getPrivateCode().getValue()` instead.

**Feed compliance note:** Per the Italian NeTEx profile guidelines (v5.0.0, §5.2.6.1),
`PublicCode` is the correct field for the public trip number at Level 2+, and `PrivateCode`
is an internal company code. The Autolinee Toscane feed places the UFI trip number in
`<PrivateCode>` and omits `<PublicCode>` — this is a feed noncompliance. The fallback
is a workaround for this defect.

**Upstream eligibility:** NO — this fallback compensates for a specific feed noncompliance.
Upstream OTP should not fall back to `PrivateCode` generically, as it has a different
semantic meaning. The data provide  r should be asked to populate `<PublicCode>` instead.

---

## 12. `ServiceLink` geometry from direct `gml:LineString` and `OnwardServiceLinkRef`

**File:** `application/src/main/java/org/opentripplanner/netex/mapping/ServiceLinkMapper.java`

**Problem:** Trip pattern geometry was always straight lines between stop centroids (one
point per stop) for Italian NeTEx data. Three root causes:

1. **`getLinksInSequence()` always null**: The Italian NeTEx profile (EPIP) does not use
   a separate `<linksInSequence>` element on `ServiceJourneyPattern`. Instead, each
   `<StopPointInJourneyPattern>` carries an `<OnwardServiceLinkRef>` to the next link.
   `generateGeometriesFromServiceLinks()` returned immediately when `getLinksInSequence()`
   was null, never reaching any `ServiceLink` geometry.

2. **Direct `gml:LineString` on `ServiceLink`**: The Italian profile places `<gml:LineString>`
   directly on the `ServiceLink` element (per spec §5.2.5.5). OTP only looked inside
   `<projections><LinkSequenceProjection>`, so it logged `MissingProjectionInServiceLink`
   and fell back to straight lines.

3. **`gml:posList` axis order**: Italian NeTEx uses longitude/latitude order in `gml:posList`
   (e.g. `11.166 43.864`), while the existing code assumed latitude/longitude order (Norwegian
   NeTEx). The coordinate swap produced `Coordinate(lat, lon)` instead of `Coordinate(lon, lat)`,
   causing all endpoint tolerance checks to fail with distances of ~37 km.

**Fixes:**
- Added fallback in `generateGeometriesFromServiceLinks()`: when `linksInSequence` is null,
  iterate `pointsInSequence` and collect `OnwardServiceLinkRef` from each `StopPointInJourneyPattern`.
- Added fallback in `mapServiceLink()`: when `getProjections()` is null, read
  `serviceLink.getLineString()` directly.
- Extracted coordinate-to-LineString logic into `mapLineString()` helper shared by both paths.
- Auto-detect axis order in `mapLineString()`: try both lon/lat and lat/lon for the first
  coordinate pair; use whichever is closer to the known `fromStop` coordinate. This preserves
  compatibility with Norwegian NeTEx (lat/lon) while supporting Italian NeTEx (lon/lat).

**Result:** `ServiceLinkGeometryTooFar` issues dropped from 10,388 → 43. Trip pattern
geometry now contains full polylines (~764 points for a 39-stop trip vs 39 previously).

**Upstream eligibility:** YES — all three fixes address generic NeTEx compliance gaps:
- `OnwardServiceLinkRef` is a standard NeTEx pattern for expressing link sequences.
- Direct `gml:LineString` on `ServiceLink` is valid per the NeTEx schema and Italian spec.
- The axis-order auto-detection safely handles both profile conventions.

---

## 13. NeTEx `Operator` mapped to GTFS Agency when no `Authority` is present on a Line

**Files:**
- `application/src/main/java/org/opentripplanner/netex/mapping/AuthorityToAgencyMapper.java`
- `application/src/main/java/org/opentripplanner/netex/mapping/RouteMapper.java`
- `application/src/test/java/org/opentripplanner/netex/mapping/RouteMapperTest.java`

**Problem:** `RouteMapper.findOrCreateAuthority()` only looked for an OTP `Agency` (mapped from
NeTEx `Authority` elements) when resolving a Route's agency. If no Authority was found via the
Line's `RepresentedByGroupRef → Network → TransportOrganisationRef` chain or direct `AuthorityRef`,
it fell back unconditionally to a synthetic dummy agency (`Dummy-Europe/Rome`, name `"N/A"`).

The Italian NeTEx EPIP profile declares the transit company as an `<Operator>` element (which OTP
maps to an OTP `Operator` entity, not an `Agency`) and references it via `<OperatorRef>` on each
`<Line>`. There is no `<AuthorityRef>` on individual Lines, and the Network's
`TransportOrganisationRef` also points to the `Operator`. Because `Operator` entities were not
in the `agenciesById` map, all 91 ITI1 Lines were assigned to the dummy agency.

Downstream effect: every stop and route exposed through the GTFS GraphQL API and Ganesha showed
`agencyID = "ITI1:Dummy-Europe/Rome"` and `agencyName = "N/A"` instead of
`"Autolinee Toscane S.p.A."`.

**Fix:**

1. `AuthorityToAgencyMapper`: added `mapOperatorToAgency(Operator source)` which creates an
   `Agency` from an OTP `Operator`, reusing the feed timezone from the mapper instance.

2. `RouteMapper.findOrCreateAuthority()`: added a fallback between the existing authority lookup
   and the dummy-agency creation. When `agency` is still null after the authority lookup, the
   method now checks `line.getOperatorRef()`. If the referenced `Operator` exists in
   `operatorsById`, an `Agency` is created from it (and cached in `agenciesById` so subsequent
   lines sharing the same operator reuse the same `Agency` instance). The dummy agency is only
   created if neither an `Authority` nor an `Operator` can be resolved.

3. `RouteMapperTest`: added `mapRouteUsesOperatorAsAgencyWhenNoAuthorityFound()` which registers
   an `Operator` in the transit builder, sets only an `OperatorRef` (no `AuthorityRef`, no
   Network) on a `Line`, and asserts that the resulting route's agency reflects the operator's
   id, name and url — not the dummy fallback.

**Result:** OTP now exposes `ITI1:IT:ITI1:Operator:bus:AutolineeToscane` (`Autolinee Toscane
S.p.A.`, `https://www.at-bus.it`) as the agency for all ITI1 routes and stops. The dummy agency
is no longer created.

**Upstream eligibility:** YES — this is a generic NeTEx fix. NeTEx feeds that declare operators
without corresponding authorities are valid per the spec and the Italian profile. Any OTP
deployment consuming such a feed benefits from this change. Should be proposed as a PR to
upstream OTP.

---

## 14. Clamp negative hop/dwell times on SIRI-ET updates (instead of rejecting)

**Files:**
- `application/src/main/java/org/opentripplanner/transit/model/timetable/RealTimeTripTimesBuilder.java`
- `application/src/main/java/org/opentripplanner/updater/trip/siri/ModifiedTripBuilder.java`

**Problem:** AT's SIRI-ET feed sometimes reports slightly non-monotonic times (e.g. an updated
`ExpectedDepartureTime` without a matching `ExpectedArrivalTime`). OTP rejects these wholesale with
`NEGATIVE_HOP_TIME` / `NEGATIVE_DWELL_TIME`, dropping the entire real-time update for the trip.

**Fix:** added `RealTimeTripTimesBuilder.clampNonDecreasingTimes()`, which raises any violating
arrival/departure to enforce monotonicity, invoked from `ModifiedTripBuilder` before building.
**Scoped to the SIRI-ET update path only** — `RealTimeTripTimes` keeps the strict validation, so
GTFS-RT and added/extra-call trips still reject non-monotonic times. (In the 2.8.1 fork the clamp
lived in `RealTimeTripTimes.validateNonIncreasingTimes()`, which over-reached to all real-time
sources; reverted and re-scoped during the 2.9.0 rebase.)

**Upstream eligibility:** PARTIAL — graceful clamping is reasonable but changes behavior; upstream
would likely want it behind a config flag. Discuss before proposing.

---

## 15. Accept partial (in-progress) SIRI-ET updates

**Files:**
- `application/src/main/java/org/opentripplanner/updater/trip/siri/ModifiedTripBuilder.java`

**Problem:** SIRI-ET feeds for in-progress trips send only the remaining (future) stops. OTP 2.9.0
rejects these with `TOO_FEW_STOPS`, losing real-time for every running trip.

**Fix:** `ModifiedTripBuilder` accepts updates with fewer calls than pattern stops (an `isPartial`
flag): unmatched pattern stops keep their scheduled times; matched stops get the real-time values.
An empty update (zero calls) is still rejected. Calls are matched to stops by `StopPointRef`
(2.9.0's existing mechanism), so the 2.8.1 patch's `CallWrapper.getOrder()` addition was unnecessary.

**Upstream eligibility:** YES — partial in-progress updates are common in SIRI-ET; a generic OTP
improvement. Propose to upstream.

---

## 16. Interpret zone-less SIRI datetimes as Europe/Rome (Italian SIRI profile §4.1)

**Files:**
- `application/src/main/java/org/opentripplanner/updater/support/siri/SiriHelper.java`

**Problem:** AT's SIRI-ET feed omits the UTC offset on journey times (e.g. `2026-06-15T10:40:36`).
The `org.entur` JAXB model parses offset-less datetimes as UTC, shifting every real-time time by the
CET/CEST offset (+2h in summer) and inflating computed delays by ~7200s. The Italian SIRI profile
§4.1 permits omitting the offset but mandates interpreting such values as Italian local time
(DST-aware), **not** UTC.

**Fix:** `SiriHelper.unmarshal` normalizes any zone-less ISO datetime to the correct Europe/Rome
offset (DST-aware) before JAXB. Values already carrying an offset or `Z` are untouched, so compliant
feeds are unaffected. Configurable via `-Dotp.siri.defaultZone`.

**Upstream eligibility:** YES (as a configurable default zone) — offset-less SIRI is permitted by the
standard, so OTP unconditionally assuming UTC is arguably a bug. Propose to upstream as an opt-in.

---

## 17. OTP 2.9.0 rebase — API adaptations & build

Mechanical changes to carry the above onto upstream 2.9.0 (no behavioral change of their own):
- `GeometryUtils` / `SphericalDistanceLibrary` moved `framework.geometry` → `street.geometry`.
- `ServiceLinkMapper` uses 2.9.0's robust coordinate extraction (`posList` **and** `pos` elements) to
  avoid an NPE on EPIP geometries that use `pos` (caught by `ServiceLinkMapperTest`).
- `RealTimeTripTimes` import relocations (`core.model.i18n.I18NString`,
  `core.model.accessibility.Accessibility`).
- Test: `OtpTransitServiceBuilder` → `TransitDataImportBuilder`.
- `ModifiedTripBuilder` now throws `UpdateException` (2.9.0) rather than returning the 2.8.1 `Result<>`.
- **Build + runtime require Java 25** (`<release>25</release>`); `Dockerfile` base images moved
  `eclipse-temurin` 21 → 25. (`Dockerfile` is gitignored, so this lives on disk for the manual build.)

**Verification:** full `mvn -pl application -am test` on JDK 25 — 5238 tests, 0 errors (5 pre-existing
i18n/locale failures unrelated to these changes); `otp-shaded` packages to a runnable jar on Java 25.
