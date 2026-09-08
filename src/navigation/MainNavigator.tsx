import React from "react";
import { Platform, Pressable, View } from "react-native";
import { createBottomTabNavigator } from "@react-navigation/bottom-tabs";
import { createNativeStackNavigator } from "@react-navigation/native-stack";
import { MaterialCommunityIcons } from "@expo/vector-icons";
import { useAppTheme } from "../theme";
import type { FinanceStackParamList, MainTabParamList, ProfileStackParamList, TripsStackParamList } from "./types";

import TripListScreen from "../screens/trips/TripListScreen";
import CreateTripScreen from "../screens/trips/CreateTripScreen";
import TripDetailScreen from "../screens/trips/TripDetailScreen";
import ExpenseListScreen from "../screens/trips/ExpenseListScreen";
import ExpenseFormScreen from "../screens/trips/ExpenseFormScreen";
import PlaceListScreen from "../screens/trips/PlaceListScreen";
import PlaceFormScreen from "../screens/trips/PlaceFormScreen";
import SettlementScreen from "../screens/trips/SettlementScreen";
import TripNotesScreen from "../screens/trips/TripNotesScreen";
import FriendsScreen from "../screens/friends/FriendsScreen";
import ProfileScreen from "../screens/profile/ProfileScreen";
import ChangePasswordScreen from "../screens/profile/ChangePasswordScreen";
import TransactionListScreen from "../features/finance/screens/TransactionListScreen";
import TransactionFormScreen from "../features/finance/screens/TransactionFormScreen";
import StatisticsScreen from "../features/finance/screens/StatisticsScreen";
import CategoryManagerScreen from "../features/finance/screens/CategoryManagerScreen";

const Tab = createBottomTabNavigator<MainTabParamList>();
const TripsStack = createNativeStackNavigator<TripsStackParamList>();
const FinanceStack = createNativeStackNavigator<FinanceStackParamList>();
const ProfileStack = createNativeStackNavigator<ProfileStackParamList>();

/** "Chuyến đi" tab stack: trip list/create/detail plus everything reached from a trip's detail hub
 * (expenses, places, settlement, notes). */
function TripsNavigator() {
  return (
    <TripsStack.Navigator>
      <TripsStack.Screen name="TripList" component={TripListScreen} options={{ title: "Chuyến đi" }} />
      <TripsStack.Screen name="CreateTrip" component={CreateTripScreen} options={{ title: "Tạo chuyến đi" }} />
      <TripsStack.Screen
        name="TripDetail"
        component={TripDetailScreen}
        options={({ route }) => ({ title: route.params.tripName })}
      />
      <TripsStack.Screen name="ExpenseList" component={ExpenseListScreen} options={{ title: "Chi tiêu" }} />
      <TripsStack.Screen name="ExpenseForm" component={ExpenseFormScreen} options={{ title: "Thêm khoản chi" }} />
      <TripsStack.Screen name="PlaceList" component={PlaceListScreen} options={{ title: "Địa điểm" }} />
      <TripsStack.Screen name="PlaceForm" component={PlaceFormScreen} options={{ title: "Thêm địa điểm" }} />
      <TripsStack.Screen name="Settlement" component={SettlementScreen} options={{ title: "Công nợ" }} />
      <TripsStack.Screen name="TripNotes" component={TripNotesScreen} options={{ title: "Ghi chú" }} />
    </TripsStack.Navigator>
  );
}

/** "Chi tiêu" tab stack: the personal-finance feature's own screens (`src/features/finance/`),
 * wired here rather than in that feature's own directory since only the composition root
 * (navigation) is allowed to depend on a feature's screens — see mobile-app/CLAUDE.md §6.1. */
function FinanceNavigator() {
  return (
    <FinanceStack.Navigator>
      <FinanceStack.Screen
        name="TransactionList"
        component={TransactionListScreen}
        options={({ navigation }) => ({
          title: "Chi tiêu cá nhân",
          // In the header rather than as extra tabs: both are occasional actions, and a
          // four-item bottom bar is already at the point where labels start truncating.
          headerRight: () => (
            <View style={{ flexDirection: "row", gap: 16, marginRight: 8 }}>
              <MaterialCommunityIcons
                name="chart-donut"
                size={22}
                onPress={() => navigation.navigate("Statistics")}
              />
              <MaterialCommunityIcons
                name="shape-outline"
                size={22}
                onPress={() => navigation.navigate("CategoryManager")}
              />
            </View>
          ),
        })}
      />
      <FinanceStack.Screen name="TransactionForm" component={TransactionFormScreen} options={{ title: "Giao dịch" }} />
      <FinanceStack.Screen name="Statistics" component={StatisticsScreen} options={{ title: "Thống kê" }} />
      <FinanceStack.Screen name="CategoryManager" component={CategoryManagerScreen} options={{ title: "Danh mục" }} />
    </FinanceStack.Navigator>
  );
}

/** "Hồ sơ" tab stack: profile view/edit + change-password. */
function ProfileNavigator() {
  return (
    <ProfileStack.Navigator>
      <ProfileStack.Screen name="Profile" component={ProfileScreen} options={{ title: "Hồ sơ cá nhân" }} />
      <ProfileStack.Screen
        name="ChangePassword"
        component={ChangePasswordScreen}
        options={{ title: "Đổi mật khẩu" }}
      />
    </ProfileStack.Navigator>
  );
}

/**
 * The signed-in app's 4-tab shell (Chuyến đi / Chi tiêu / Bạn bè / Hồ sơ), mounted by
 * `AppNavigator` once `useAuth().isAuthenticated` is true. Each tab (except Bạn bè, a single
 * screen) is its own stack navigator — see {@link TripsNavigator}, {@link FinanceNavigator},
 * {@link ProfileNavigator}.
 *
 * Overrides `tabBarButton` with a `Pressable` carrying an explicit, bounded Android ripple — the
 * library's default borderless ripple visibly bled into neighbouring tabs on press (reported
 * 2026-09-08, see mobile-app/CLAUDE.md §6.2); this must stay in place rather than reverting to
 * default `screenOptions`.
 */
export default function MainNavigator() {
  const { colors } = useAppTheme();

  return (
    <Tab.Navigator
      screenOptions={{
        headerShown: false,
        // The default borderless Android ripple isn't clipped to the tab item's bounds —
        // it visibly bleeds into neighbouring tabs on every press (reported 2026-09-08).
        // A bounded, theme-coloured ripple fixes both: containment and colour consistency.
        tabBarButton: ({ ref: _ref, ...props }) => (
          <Pressable
            {...props}
            android_ripple={
              Platform.OS === "android" ? { color: colors.primary + "33", borderless: false } : undefined
            }
            style={[props.style, { overflow: "hidden" }]}
          />
        ),
      }}
    >
      <Tab.Screen
        name="TripsTab"
        component={TripsNavigator}
        options={{
          title: "Chuyến đi",
          tabBarIcon: ({ color, size }) => <MaterialCommunityIcons name="compass-outline" color={color} size={size} />,
        }}
      />
      <Tab.Screen
        name="FinanceTab"
        component={FinanceNavigator}
        options={{
          title: "Chi tiêu",
          tabBarIcon: ({ color, size }) => <MaterialCommunityIcons name="wallet-outline" color={color} size={size} />,
        }}
      />
      <Tab.Screen
        name="FriendsTab"
        component={FriendsScreen}
        options={{
          title: "Bạn bè",
          headerShown: true,
          tabBarIcon: ({ color, size }) => <MaterialCommunityIcons name="account-group-outline" color={color} size={size} />,
        }}
      />
      <Tab.Screen
        name="ProfileTab"
        component={ProfileNavigator}
        options={{
          title: "Hồ sơ",
          tabBarIcon: ({ color, size }) => <MaterialCommunityIcons name="account-outline" color={color} size={size} />,
        }}
      />
    </Tab.Navigator>
  );
}
