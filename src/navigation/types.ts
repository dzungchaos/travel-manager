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

export type ProfileStackParamList = {
  Profile: undefined;
  ChangePassword: undefined;
};

export type MainTabParamList = {
  TripsTab: undefined;
  FriendsTab: undefined;
  ProfileTab: undefined;
};
