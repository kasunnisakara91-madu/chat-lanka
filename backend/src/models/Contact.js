import mongoose from 'mongoose';

const contactSchema = new mongoose.Schema(
  {
    ownerId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: 'User',
      required: true,
      index: true,
    },
    contactUserId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: 'User',
      required: true,
    },
    phoneNumber: {
      type: String,
      required: true,
      trim: true,
    },
    nickname: {
      type: String,
      trim: true,
      maxlength: 60,
      default: '',
    },
  },
  { timestamps: true }
);

contactSchema.index({ ownerId: 1, contactUserId: 1 }, { unique: true });

export const Contact = mongoose.model('Contact', contactSchema);
