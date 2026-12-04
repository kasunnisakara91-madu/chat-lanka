package com.example.data.remote

import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.HTTP
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

interface ChatLankaApi {
    @GET("/api/health")
    suspend fun health(): HealthDto

    // Auth
    @POST("/api/auth/register")
    suspend fun register(@Body body: RegisterRequest): ApiResponse<AuthDataDto>

    @POST("/api/auth/login")
    suspend fun login(@Body body: LoginRequest): ApiResponse<AuthDataDto>

    @POST("/api/auth/refresh")
    suspend fun refresh(@Body body: RefreshRequest): ApiResponse<RefreshDataDto>

    @POST("/api/auth/logout")
    suspend fun logout(@Body body: Map<String, String>): ApiResponse<Any?>

    @POST("/api/auth/forgot-password")
    suspend fun forgotPassword(@Body body: ForgotPasswordRequest): ApiResponse<ForgotPasswordDataDto>

    @HTTP(method = "DELETE", path = "/api/auth/account", hasBody = true)
    suspend fun deleteAccount(@Body body: Map<String, String>): ApiResponse<Any?>

    // Users & Keys
    @GET("/api/users/profile")
    suspend fun getProfile(): ApiResponse<UserDto>

    @PATCH("/api/users/profile")
    suspend fun updateProfile(@Body body: UpdateProfileRequest): ApiResponse<UserDto>

    @Multipart
    @POST("/api/users/profile/avatar")
    suspend fun uploadAvatar(@Part avatar: MultipartBody.Part): ApiResponse<UserDto>

    @GET("/api/users/search")
    suspend fun searchUsers(
        @Query("q") query: String,
        @Query("countryCode") countryCode: String = "LK",
    ): ApiResponse<List<UserDto>>

    @GET("/api/users/contacts")
    suspend fun getContacts(): ApiResponse<List<ContactDto>>

    @POST("/api/users/contacts")
    suspend fun syncContacts(@Body body: Map<String, @JvmSuppressWildcards Any>): ApiResponse<List<ContactDto>>

    @GET("/api/users/block")
    suspend fun getBlockedUsers(): ApiResponse<List<BlockedUserDto>>

    @POST("/api/users/block")
    suspend fun blockUser(@Body body: Map<String, String>): ApiResponse<Any?>

    @DELETE("/api/users/block/{targetUserId}")
    suspend fun unblockUser(@Path("targetUserId") targetUserId: String): ApiResponse<Any?>

    @POST("/api/users/keys")
    suspend fun upsertEncryptionKey(@Body body: Map<String, @JvmSuppressWildcards Any>): ApiResponse<EncryptionKeyDto>

    @GET("/api/users/keys/{userId}")
    suspend fun getUserEncryptionKeys(@Path("userId") userId: String): ApiResponse<List<EncryptionKeyDto>>

    // Conversations
    @GET("/api/conversations")
    suspend fun listConversations(
        @Query("page") page: Int = 1,
        @Query("archived") archived: Boolean = false,
    ): ApiResponse<List<ConversationDto>>

    @POST("/api/conversations/private")
    suspend fun createPrivateConversation(@Body body: Map<String, String>): ApiResponse<ConversationDto>

    @PATCH("/api/conversations/{id}/pin")
    suspend fun togglePin(@Path("id") id: String): ApiResponse<Map<String, Boolean>>

    @PATCH("/api/conversations/{id}/mute")
    suspend fun toggleMute(@Path("id") id: String): ApiResponse<Map<String, Boolean>>

    @PATCH("/api/conversations/{id}/archive")
    suspend fun toggleArchive(@Path("id") id: String): ApiResponse<Map<String, Boolean>>

    @POST("/api/conversations/{id}/clear")
    suspend fun clearConversation(@Path("id") id: String): ApiResponse<Any?>

    // Messages
    @GET("/api/messages/{conversationId}")
    suspend fun listMessages(
        @Path("conversationId") conversationId: String,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 35,
        @Query("q") query: String = "",
    ): ApiResponse<List<MessageDto>>

    @POST("/api/messages")
    suspend fun sendMessage(@Body body: SendMessageRequest): ApiResponse<MessageDto>

    @Multipart
    @POST("/api/messages/upload")
    suspend fun uploadMessageMedia(@Part file: MultipartBody.Part): ApiResponse<UploadMediaResponseDto>

    @PATCH("/api/messages/{id}")
    suspend fun editMessage(
        @Path("id") id: String,
        @Body body: Map<String, @JvmSuppressWildcards Any>,
    ): ApiResponse<MessageDto>

    @DELETE("/api/messages/{id}")
    suspend fun deleteMessage(
        @Path("id") id: String,
        @Query("forEveryone") forEveryone: Boolean = false,
    ): ApiResponse<Any?>

    @POST("/api/messages/{id}/react")
    suspend fun reactMessage(
        @Path("id") id: String,
        @Body body: Map<String, String>,
    ): ApiResponse<List<ReactionDto>>

    @POST("/api/messages/{id}/forward")
    suspend fun forwardMessage(
        @Path("id") id: String,
        @Body body: Map<String, @JvmSuppressWildcards Any>,
    ): ApiResponse<MessageDto>

    // Groups
    @GET("/api/groups")
    suspend fun listGroups(): ApiResponse<List<GroupDto>>

    @POST("/api/groups")
    suspend fun createGroup(@Body body: CreateGroupRequest): ApiResponse<Map<String, @JvmSuppressWildcards Any>>

    @GET("/api/groups/{id}")
    suspend fun getGroupDetails(@Path("id") id: String): ApiResponse<GroupDetailDto>

    @POST("/api/groups/{id}/members")
    suspend fun addGroupMembers(
        @Path("id") id: String,
        @Body body: Map<String, List<String>>,
    ): ApiResponse<Any?>

    @DELETE("/api/groups/{id}/members/{userId}")
    suspend fun removeGroupMember(
        @Path("id") id: String,
        @Path("userId") userId: String,
    ): ApiResponse<Any?>

    @PATCH("/api/groups/{id}/admins/{userId}")
    suspend fun toggleGroupAdmin(
        @Path("id") id: String,
        @Path("userId") userId: String,
    ): ApiResponse<Map<String, String>>

    @POST("/api/groups/{id}/leave")
    suspend fun leaveGroup(@Path("id") id: String): ApiResponse<Any?>

    // Status
    @GET("/api/status")
    suspend fun getStatusFeed(): ApiResponse<List<StatusDto>>

    @POST("/api/status")
    suspend fun createTextStatus(@Body body: Map<String, String>): ApiResponse<Any?>

    @Multipart
    @POST("/api/status")
    suspend fun createMediaStatus(
        @Part media: MultipartBody.Part,
        @Part("type") type: RequestBody,
        @Part("caption") caption: RequestBody,
        @Part("privacy") privacy: RequestBody,
    ): ApiResponse<Any?>

    @POST("/api/status/{id}/view")
    suspend fun viewStatus(@Path("id") id: String): ApiResponse<Any?>

    @GET("/api/status/{id}/views")
    suspend fun getStatusViewers(@Path("id") id: String): ApiResponse<List<StatusViewerDto>>

    @DELETE("/api/status/{id}")
    suspend fun deleteStatus(@Path("id") id: String): ApiResponse<Any?>

    // Calls & ICE
    @GET("/api/calls")
    suspend fun getCallHistory(): ApiResponse<List<CallDto>>

    @GET("/api/calls/ice-servers")
    suspend fun getIceServers(): ApiResponse<IceConfigResponseDto>

    // Reports
    @POST("/api/reports")
    suspend fun submitReport(@Body body: Map<String, String>): ApiResponse<Any?>
}
