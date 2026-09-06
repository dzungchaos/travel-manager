export type AuthStackParamList = {
  Login: undefined;
  Register: undefined;
  ForgotPassword: undefined;
};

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

export type ProfileStackParamList = {
  Profile: undefined;
  ChangePassword: undefined;
};

export type MainTabParamList = {
  TripsTab: undefined;
  FinanceTab: undefined;
  FriendsTab: undefined;
  ProfileTab: undefined;
};
