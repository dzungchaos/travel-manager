/** Screens reachable while signed out — see `AuthNavigator`. */
export type AuthStackParamList = {
  Login: undefined;
  Register: undefined;
  ForgotPassword: undefined;
};

/** Screens under the "Chuyến đi" tab — see `MainNavigator`'s `TripsNavigator`. */
export type TripsStackParamList = {
  TripList: undefined;
  CreateTrip: undefined;
  TripDetail: { tripId: number; tripName: string };
  ExpenseList: { tripId: number; defaultCurrency: string };
  ExpenseForm: { tripId: number; defaultCurrency: string };
  PlaceList: { tripId: number };
  PlaceForm: { tripId: number };
  Settlement: { tripId: number };
  TripNotes: { tripId: number };
};

/** Personal expense tracking — a separate stack from Trips because the two share no data
 * (docs/ARCHITECTURE.md §16: different bounded context, different service, different schema). */
export type FinanceStackParamList = {
  TransactionList: undefined;
  /** No `transactionId` means "create"; supplying one opens that entry for editing. */
  TransactionForm: { transactionId?: string };
  Statistics: undefined;
  CategoryManager: undefined;
};

/** Screens under the "Hồ sơ" tab — see `MainNavigator`'s `ProfileNavigator`. */
export type ProfileStackParamList = {
  Profile: undefined;
  ChangePassword: undefined;
};

/** The 4 bottom tabs of the signed-in app — see `MainNavigator`. */
export type MainTabParamList = {
  TripsTab: undefined;
  FinanceTab: undefined;
  FriendsTab: undefined;
  ProfileTab: undefined;
};
