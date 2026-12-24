import { createAsyncThunk, createSlice } from "@reduxjs/toolkit";
import { notificationApi } from "../../api/notifications";

interface NotificationsState {
  unreadCount: number;
  unreadLoading: boolean;
}

const initialState: NotificationsState = {
  unreadCount: 0,
  unreadLoading: false,
};

export const refreshUnreadCount = createAsyncThunk(
  "notifications/unreadCount",
  async () => notificationApi.unreadCount(),
);

const notificationsSlice = createSlice({
  name: "notifications",
  initialState,
  reducers: {
    resetUnreadCount(state) {
      state.unreadCount = 0;
      state.unreadLoading = false;
    },
  },
  extraReducers(builder) {
    builder
      .addCase(refreshUnreadCount.pending, (state) => {
        state.unreadLoading = true;
      })
      .addCase(refreshUnreadCount.fulfilled, (state, action) => {
        state.unreadCount = action.payload.count ?? 0;
        state.unreadLoading = false;
      })
      .addCase(refreshUnreadCount.rejected, (state) => {
        state.unreadLoading = false;
      });
  },
});

export const { resetUnreadCount } = notificationsSlice.actions;
export default notificationsSlice.reducer;
