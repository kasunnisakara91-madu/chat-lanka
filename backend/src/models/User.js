import mongoose from 'mongoose';

const userSchema = new mongoose.Schema(
  {
    phoneNumber: {
      type: String,
      required: true,
      unique: true,
      trim: true,
      index: true,
    },
    countryCode: {
      type: String,
      required: true,
      uppercase: true,
      trim: true,
      maxlength: 4,
    },
    callingCode: {
      type: String,
      required: true,
      trim: true,
      maxlength: 6,
    },
    username: {
      type: String,
      required: true,
      unique: true,
      lowercase: true,
      trim: true,
      minlength: 3,
      maxlength: 30,
      match: /^[a-z0-9_]+$/,
      index: true,
    },
    displayName: {
      type: String,
      required: true,
      trim: true,
      minlength: 1,
      maxlength: 60,
    },
    passwordHash: {
      type: String,
      required: true,
      select: false,
    },
    recoveryCodeHash: {
      type: String,
      required: true,
      select: false,
    },
    profilePicture: {
      url: { type: String, default: '' },
      publicId: { type: String, default: '' },
    },
    about: {
      type: String,
      default: 'Hey there! I am using CHAT LANKA.',
      maxlength: 160,
    },
    isOnline: {
      type: Boolean,
      default: false,
    },
    lastSeen: {
      type: Date,
      default: Date.now,
    },
    privacySettings: {
      phoneVisibility: {
        type: String,
        enum: ['everyone', 'contacts', 'nobody'],
        default: 'contacts',
      },
      lastSeenVisibility: {
        type: String,
        enum: ['everyone', 'contacts', 'nobody'],
        default: 'everyone',
      },
      onlineVisibility: {
        type: String,
        enum: ['everyone', 'contacts', 'nobody'],
        default: 'everyone',
      },
      profilePhotoVisibility: {
        type: String,
        enum: ['everyone', 'contacts', 'nobody'],
        default: 'everyone',
      },
    },
  },
  { timestamps: true }
);

userSchema.index({ displayName: 'text', username: 'text' });

userSchema.methods.toPublicProfile = function toPublicProfile({ includePhone = false } = {}) {
  return {
    id: this._id.toString(),
    username: this.username,
    displayName: this.displayName,
    phoneNumber: includePhone ? this.phoneNumber : undefined,
    profilePicture: this.privacySettings?.profilePhotoVisibility === 'nobody' ? '' : (this.profilePicture?.url || ''),
    about: this.about,
    isOnline: this.privacySettings?.onlineVisibility === 'nobody' ? false : this.isOnline,
    lastSeen: this.privacySettings?.lastSeenVisibility === 'nobody' ? null : this.lastSeen,
  };
};

export const User = mongoose.model('User', userSchema);
