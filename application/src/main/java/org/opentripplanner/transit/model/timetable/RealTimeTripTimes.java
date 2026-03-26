package org.opentripplanner.transit.model.timetable;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.function.IntUnaryOperator;
import javax.annotation.Nullable;
import org.opentripplanner.framework.i18n.I18NString;
import org.opentripplanner.transit.model.basic.Accessibility;
import org.opentripplanner.transit.model.timetable.booking.BookingInfo;
import org.opentripplanner.utils.lang.IntUtils;

/**
 * A TripTimes represents the arrival and departure times for a single trip in an Timetable. It is
 * carried along by States when routing to ensure that they have a consistent, fast view of the trip
 * when realtime updates have been applied. All times are expressed as seconds since midnight (as in
 * GTFS).
 */

public final class RealTimeTripTimes implements TripTimes {

  private final ScheduledTripTimes scheduledTripTimes;

  private final int[] arrivalTimes;
  private final int[] departureTimes;
  private final RealTimeState realTimeState;
  private final StopRealTimeState[] stopRealTimeStates;

  @Nullable
  private final I18NString tripHeadsign;

  private final I18NString[] stopHeadsigns;
  private final OccupancyStatus[] occupancyStatus;
  private final Accessibility wheelchairAccessibility;

  RealTimeTripTimes(RealTimeTripTimesBuilder builder) {
    scheduledTripTimes = builder.scheduledTripTimes();
    arrivalTimes = builder.arrivalTimes();
    departureTimes = builder.departureTimes();
    realTimeState = builder.realTimeState();
    stopRealTimeStates = builder.stopRealTimeStates();
    tripHeadsign = builder.tripHeadsign();
    stopHeadsigns = builder.stopHeadsigns();
    occupancyStatus = builder.occupancyStatus();
    wheelchairAccessibility = builder.wheelchairAccessibility();
    validateNonIncreasingTimes();
  }

  /**
   * Replace the scheduled times, leaving everything else intact. Used to change service code.
   */
  private RealTimeTripTimes(RealTimeTripTimes original, ScheduledTripTimes scheduledTripTimes) {
    this.scheduledTripTimes = scheduledTripTimes;
    this.arrivalTimes = original.arrivalTimes;
    this.departureTimes = original.departureTimes;
    this.realTimeState = original.realTimeState;
    this.stopRealTimeStates = original.stopRealTimeStates;
    this.tripHeadsign = original.tripHeadsign;
    this.stopHeadsigns = original.stopHeadsigns;
    this.occupancyStatus = original.occupancyStatus;
    this.wheelchairAccessibility = original.wheelchairAccessibility;
  }

  /**
   * Time shift all the times, including scheduled and real times. Used to change time zone.
   */
  private RealTimeTripTimes(RealTimeTripTimes original, int timeShift) {
    this.scheduledTripTimes = original.scheduledTripTimes
      .copyOfNoDuplication()
      .plusTimeShift(timeShift)
      .build();
    this.arrivalTimes = IntUtils.shiftArray(timeShift, original.arrivalTimes);
    this.departureTimes = IntUtils.shiftArray(timeShift, original.departureTimes);
    this.realTimeState = original.realTimeState;
    this.stopRealTimeStates = original.stopRealTimeStates;
    this.tripHeadsign = original.tripHeadsign;
    this.stopHeadsigns = original.stopHeadsigns;
    this.occupancyStatus = original.occupancyStatus;
    this.wheelchairAccessibility = original.wheelchairAccessibility;
  }

  ScheduledTripTimes scheduledTripTimes() {
    return scheduledTripTimes;
  }

  @Override
  public RealTimeTripTimesBuilder createRealTimeWithoutScheduledTimes() {
    return new RealTimeTripTimesBuilder(scheduledTripTimes);
  }

  @Override
  public RealTimeTripTimesBuilder createRealTimeFromScheduledTimes() {
    return RealTimeTripTimesBuilder.fromScheduledTimes(scheduledTripTimes);
  }

  /**
   * Both trip_headsign and stop_headsign (per stop on a particular trip) are optional GTFS fields.
   * A trip may not have a headsign, in which case we should fall back on a Timetable or
   * Pattern-level headsign. Such a string will be available when we give TripPatterns or
   * StopPatterns unique human readable route variant names, but a TripTimes currently does not have
   * a pointer to its enclosing timetable or pattern.
   */
  @Nullable
  public I18NString getHeadsign(final int stop) {
    return stopHeadsigns[stop] != null ? stopHeadsigns[stop] : tripHeadsign;
  }

  @Override
  public List<String> getHeadsignVias(final int stop) {
    return scheduledTripTimes.getHeadsignVias(stop);
  }

  /**
   * @return the whole trip's headsign. Individual stops can have different headsigns.
   */
  @Nullable
  @Override
  public I18NString getTripHeadsign() {
    return tripHeadsign;
  }

  /**
   * The time in seconds after midnight at which the vehicle should arrive at the given stop
   * according to the original schedule.
   */
  @Override
  public int getScheduledArrivalTime(final int stop) {
    return scheduledTripTimes.getScheduledArrivalTime(stop);
  }

  /**
   * The time in seconds after midnight at which the vehicle should leave the given stop according
   * to the original schedule.
   */
  @Override
  public int getScheduledDepartureTime(final int stop) {
    return scheduledTripTimes.getScheduledDepartureTime(stop);
  }

  /**
   * The time in seconds after midnight at which the vehicle arrives at each stop, accounting for
   * any real-time updates.
   */
  @Override
  public int getArrivalTime(final int stop) {
    return arrivalTimes[stop];
  }

  /**
   * The time in seconds after midnight at which the vehicle leaves each stop, accounting for any
   * real-time updates.
   */
  @Override
  public int getDepartureTime(final int stop) {
    return departureTimes[stop];
  }

  /** @return the difference between the scheduled and actual arrival times at this stop. */
  @Override
  public int getArrivalDelay(final int stop) {
    return getArrivalTime(stop) - scheduledTripTimes.getScheduledArrivalTime(stop);
  }

  /** @return the difference between the scheduled and actual departure times at this stop. */
  @Override
  public int getDepartureDelay(final int stop) {
    return getDepartureTime(stop) - scheduledTripTimes.getScheduledDepartureTime(stop);
  }

  public boolean isCancelledStop(int stop) {
    return isStopRealTimeStates(stop, StopRealTimeState.CANCELLED);
  }

  public boolean isRecordedStop(int stop) {
    return isStopRealTimeStates(stop, StopRealTimeState.RECORDED);
  }

  public boolean isNoDataStop(int stop) {
    return isStopRealTimeStates(stop, StopRealTimeState.NO_DATA);
  }

  public boolean isPredictionInaccurate(int stop) {
    return isStopRealTimeStates(stop, StopRealTimeState.INACCURATE_PREDICTIONS);
  }

  public boolean isRealTimeUpdated(int stop) {
    return (
      realTimeState != RealTimeState.SCHEDULED &&
      !isStopRealTimeStates(stop, StopRealTimeState.NO_DATA)
    );
  }

  /**
   * This is only for API-purposes (does not affect routing).
   */
  @Override
  public OccupancyStatus getOccupancyStatus(int stop) {
    if (this.occupancyStatus == null) {
      return OccupancyStatus.NO_DATA_AVAILABLE;
    }
    return this.occupancyStatus[stop];
  }

  OccupancyStatus[] copyOccupancyStatus() {
    return occupancyStatus.clone();
  }

  @Override
  public BookingInfo getDropOffBookingInfo(int stop) {
    return scheduledTripTimes.getDropOffBookingInfo(stop);
  }

  @Override
  public BookingInfo getPickupBookingInfo(int stop) {
    return scheduledTripTimes.getPickupBookingInfo(stop);
  }

  @Override
  public boolean isScheduled() {
    return realTimeState == RealTimeState.SCHEDULED;
  }

  @Override
  public boolean isCanceledOrDeleted() {
    return isCanceled() || isDeleted();
  }

  @Override
  public boolean isCanceled() {
    return realTimeState == RealTimeState.CANCELED;
  }

  @Override
  public boolean isDeleted() {
    return realTimeState == RealTimeState.DELETED;
  }

  @Override
  public RealTimeState getRealTimeState() {
    return realTimeState;
  }

  /**
   * When creating a scheduled TripTimes or wrapping it in updates, we could potentially imply
   * negative running or dwell times. We really don't want those being used in routing. This method
   * checks that all internal times are increasing and clamps any violations to enforce
   * monotonicity. This allows real-time updates from SIRI-ET producers that only update
   * ExpectedDepartureTime without updating ExpectedArrivalTime.
   *
   * Note! This is a duplicate (almost) of the same method in ScheduledTripTimes.
   * We should aim for just one implementation.
   */
  private void validateNonIncreasingTimes() {
    final int nStops = scheduledTripTimes.getNumStops();
    int prevDep = -9_999_999;
    for (int s = 0; s < nStops; s++) {
      int arr = arrivalTimes[s];
      int dep = departureTimes[s];

      // Clamp arrival to be >= previous departure (fix negative hop)
      if (prevDep > arr) {
        arrivalTimes[s] = prevDep;
        arr = prevDep;
      }
      // Clamp departure to be >= arrival (fix negative dwell)
      if (dep < arr) {
        departureTimes[s] = arr;
        dep = arr;
      }
      prevDep = dep;
    }
  }

  @Nullable
  public Accessibility getWheelchairAccessibility() {
    // No need to fall back to scheduled state, since it is copied over in the constructor
    return wheelchairAccessibility;
  }

  public int getNumStops() {
    return scheduledTripTimes.getNumStops();
  }

  /**
   * Time-shift all times on this trip. This is used when updating the time zone for the trip.
   */
  @Override
  public RealTimeTripTimes adjustTimesToGraphTimeZone(Duration shiftDelta) {
    return new RealTimeTripTimes(this, (int) shiftDelta.toSeconds());
  }

  @Override
  public int gtfsSequenceOfStopIndex(final int stop) {
    return scheduledTripTimes.gtfsSequenceOfStopIndex(stop);
  }

  @Override
  public OptionalInt stopIndexOfGtfsSequence(int stopSequence) {
    return scheduledTripTimes.stopIndexOfGtfsSequence(stopSequence);
  }

  @Override
  public boolean isTimepoint(final int stopIndex) {
    return scheduledTripTimes.isTimepoint(stopIndex);
  }

  @Override
  public int getServiceCode() {
    return scheduledTripTimes.getServiceCode();
  }

  public RealTimeTripTimes withServiceCode(int serviceCode) {
    return new RealTimeTripTimes(
      this,
      scheduledTripTimes.copyOfNoDuplication().withServiceCode(serviceCode).build()
    );
  }

  @Override
  public Trip getTrip() {
    return scheduledTripTimes.getTrip();
  }

  StopRealTimeState[] copyStopRealTimeStates() {
    return stopRealTimeStates.clone();
  }

  /**
   * The real-time states for a given stops. If the state is DEFAULT for a stop,
   * the {@link #getRealTimeState()} should determine the realtime state of the stop.
   * <p>
   * This is only for API-purposes (does not affect routing).
   */
  private boolean isStopRealTimeStates(int stop, StopRealTimeState state) {
    return stopRealTimeStates != null && stopRealTimeStates[stop] == state;
  }

  I18NString[] copyStopHeadsigns() {
    return stopHeadsigns.clone();
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (o == null || getClass() != o.getClass()) return false;
    RealTimeTripTimes that = (RealTimeTripTimes) o;
    return (
      Objects.equals(scheduledTripTimes, that.scheduledTripTimes) &&
      Objects.deepEquals(arrivalTimes, that.arrivalTimes) &&
      Objects.deepEquals(departureTimes, that.departureTimes) &&
      realTimeState == that.realTimeState &&
      Objects.deepEquals(stopRealTimeStates, that.stopRealTimeStates) &&
      Objects.equals(tripHeadsign, that.tripHeadsign) &&
      Objects.deepEquals(stopHeadsigns, that.stopHeadsigns) &&
      Objects.deepEquals(occupancyStatus, that.occupancyStatus) &&
      wheelchairAccessibility == that.wheelchairAccessibility
    );
  }

  @Override
  public int hashCode() {
    return Objects.hash(
      scheduledTripTimes,
      Arrays.hashCode(arrivalTimes),
      Arrays.hashCode(departureTimes),
      realTimeState,
      Arrays.hashCode(stopRealTimeStates),
      tripHeadsign,
      Arrays.hashCode(stopHeadsigns),
      Arrays.hashCode(occupancyStatus),
      wheelchairAccessibility
    );
  }
}
