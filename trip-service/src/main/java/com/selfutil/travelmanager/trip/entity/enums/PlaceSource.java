package com.selfutil.travelmanager.trip.entity.enums;

/**
 * How a {@link com.selfutil.travelmanager.trip.entity.Place} row came to exist. Determines
 * which timestamp {@code PlaceService#filter} treats as the place's "effective" date for
 * date-range filtering (docs/CLAUDE.md §6.5).
 */
public enum PlaceSource {
    /** Entered directly by a user on the trip's Places tab/screen. Filtered by the place row's own {@code createdAt}. */
    MANUAL,
    /** Created as a side effect of attaching a brand-new place while logging an expense. Filtered by the linked expense's {@code spentAt} instead of the place's own {@code createdAt}, since that's the date the user actually means. */
    EXPENSE
}
