import React from "react";
import { createBottomTabNavigator } from "@react-navigation/bottom-tabs";
import { createNativeStackNavigator } from "@react-navigation/native-stack";
import { MaterialCommunityIcons } from "@expo/vector-icons";
import type { MainTabParamList, ProfileStackParamList, TripsStackParamList } from "./types";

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

const Tab = createBottomTabNavigator<MainTabParamList>();
const TripsStack = createNativeStackNavigator<TripsStackParamList>();
const ProfileStack = createNativeStackNavigator<ProfileStackParamList>();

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

export default function MainNavigator() {
  return (
    <Tab.Navigator screenOptions={{ headerShown: false }}>
      <Tab.Screen
        name="TripsTab"
        component={TripsNavigator}
        options={{
          title: "Chuyến đi",
          tabBarIcon: ({ color, size }) => <MaterialCommunityIcons name="compass-outline" color={color} size={size} />,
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
