package com.example.mymessenger;

import android.content.Context;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.method.ScrollingMovementMethod;
import android.text.style.BackgroundColorSpan;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ChatAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private static final int VIEW_TYPE_MESSAGE = 0;
    private static final int VIEW_TYPE_DATE_HEADER = 1;
    private static final int VIEW_TYPE_CONTACT_HEADER = 2;
    private static final int VIEW_TYPE_CALL_HEADER = 3;

    private List<Object> items;
    private String currentPersona;
    private String query = "";
    private SimpleDateFormat timeFormat = new SimpleDateFormat("h:mm a", Locale.getDefault());
    private SimpleDateFormat dateFormat = new SimpleDateFormat("MMM d, yyyy", Locale.getDefault());
    private ChatDao chatDao;
    private ExecutorService executor = Executors.newSingleThreadExecutor();
    private int maxMessageWidth;
    private Context context;
    private int editingMessageId = -1;
    private MessageUpdateListener updateListener;
    private Consumer<ChatMessage> onMessageClickListener;
    private Map<Integer, Persona> personaCache = new HashMap<>();
    private final int userPersonaId;
    private final int contactPersonaId;
    private final boolean isStarredMode;

    public interface MessageUpdateListener {
        void onMessagesUpdated();
    }

    // Constructor for StarredMessagesActivity (no persona IDs needed)
    public ChatAdapter(List<Object> items, String currentPersona, ChatDao chatDao, Context context,
                       MessageUpdateListener updateListener, Consumer<ChatMessage> onMessageClickListener) {
        this.currentPersona = currentPersona;
        this.items = new ArrayList<>(items);
        this.chatDao = chatDao;
        this.context = context;
        this.updateListener = updateListener;
        this.onMessageClickListener = onMessageClickListener;
        this.userPersonaId = -1; // Not used in starred mode
        this.contactPersonaId = -1; // Not used in starred mode
        this.isStarredMode = "starred".equals(currentPersona);
        DisplayMetrics displayMetrics = context.getResources().getDisplayMetrics();
        this.maxMessageWidth = (int) (displayMetrics.widthPixels * 0.75);
    }

    // Constructor for ChatActivity (with persona IDs)
    public ChatAdapter(List<Object> items, String currentPersona, ChatDao chatDao, Context context,
                       MessageUpdateListener updateListener, int userPersonaId, int contactPersonaId) {
        this.currentPersona = currentPersona;
        this.items = new ArrayList<>(items);
        this.chatDao = chatDao;
        this.context = context;
        this.updateListener = updateListener;
        this.onMessageClickListener = null;
        this.userPersonaId = userPersonaId;
        this.contactPersonaId = contactPersonaId;
        this.isStarredMode = false;
        DisplayMetrics displayMetrics = context.getResources().getDisplayMetrics();
        this.maxMessageWidth = (int) (displayMetrics.widthPixels * 0.75);
    }

    // Constructor for ChatActivity (with persona IDs and click listener)
    public ChatAdapter(List<Object> items, String currentPersona, ChatDao chatDao, Context context,
                       MessageUpdateListener updateListener, Consumer<ChatMessage> onMessageClickListener,
                       int userPersonaId, int contactPersonaId) {
        this.currentPersona = currentPersona;
        this.items = new ArrayList<>(items);
        this.chatDao = chatDao;
        this.context = context;
        this.updateListener = updateListener;
        this.onMessageClickListener = onMessageClickListener;
        this.userPersonaId = userPersonaId;
        this.contactPersonaId = contactPersonaId;
        this.isStarredMode = false;
        DisplayMetrics displayMetrics = context.getResources().getDisplayMetrics();
        this.maxMessageWidth = (int) (displayMetrics.widthPixels * 0.75);
    }

    public void setCurrentPersona(String persona) {
        this.currentPersona = persona;
        notifyDataSetChanged();
        Log.d("ChatAdapter", "Set currentPersona to: " + persona);
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (viewType == VIEW_TYPE_DATE_HEADER) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_date_header, parent, false);
            return new DateHeaderViewHolder(view);
        } else if (viewType == VIEW_TYPE_CONTACT_HEADER) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_contact_header, parent, false);
            return new ContactHeaderViewHolder(view);
        } else if (viewType == VIEW_TYPE_CALL_HEADER) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_call_header, parent, false);
            return new CallHeaderViewHolder(view);
        } else {
            View view = LayoutInflater.from(parent.getContext()).inflate(
                    viewType == R.layout.item_chat_right ? R.layout.item_chat_right : R.layout.item_chat_left,
                    parent, false);
            return new ChatViewHolder(view);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (holder instanceof DateHeaderViewHolder) {
            String date = (String) items.get(position);
            ((DateHeaderViewHolder) holder).dateHeaderText.setText(date);
        } else if (holder instanceof ContactHeaderViewHolder) {
            String contactName = (String) items.get(position);
            ((ContactHeaderViewHolder) holder).contactNameText.setText(contactName);
        } else if (holder instanceof CallHeaderViewHolder) {
            CallRecord callRecord = (CallRecord) items.get(position);
            CallHeaderViewHolder callHolder = (CallHeaderViewHolder) holder;
            String time = timeFormat.format(new Date(callRecord.startTime));
            String text;
            int color;
            if (callRecord.status.equals("call")) {
                int minutes = (int) (callRecord.duration / 60);
                int seconds = (int) (callRecord.duration % 60);
                text = String.format("Call at %s (%02d:%02d)", time, minutes, seconds);
                color = Color.GREEN;
            } else if (callRecord.status.equals("missed")) {
                int minutes = (int) (callRecord.ringDuration / 60);
                int seconds = (int) (callRecord.ringDuration % 60);
                text = String.format("Missed call at %s (Rang for %02d:%02d)", time, minutes, seconds);
                color = Color.RED;
            } else {
                int minutes = (int) (callRecord.ringDuration / 60);
                int seconds = (int) (callRecord.ringDuration % 60);
                text = String.format("Call cut at %s (Rang for %02d:%02d)", time, minutes, seconds);
                color = Color.RED;
            }
            callHolder.callHeaderText.setText(text);
            callHolder.callHeaderText.setBackgroundColor(color);
            Log.d("ChatAdapter", "Bound call record: status=" + callRecord.status + ", text=" + text + ", color=" + (color == Color.GREEN ? "GREEN" : "RED"));
        } else {
            ChatViewHolder chatHolder = (ChatViewHolder) holder;
            ChatMessage message = (ChatMessage) items.get(position);
            LinearLayout messageContainer = chatHolder.messageContainer;

            if (message.id == editingMessageId) {
                chatHolder.messageText.setVisibility(View.GONE);
                chatHolder.messageEdit.setVisibility(View.VISIBLE);
                chatHolder.messageEdit.setText(message.getText());
                chatHolder.messageEdit.setMovementMethod(new ScrollingMovementMethod());
                chatHolder.messageEdit.setFocusable(true);
                chatHolder.messageEdit.setFocusableInTouchMode(true);
                chatHolder.messageEdit.requestFocus();
                chatHolder.messageEdit.setOnTouchListener((v, event) -> {
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                    return false;
                });
                LinearLayout.LayoutParams editParams = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
                chatHolder.messageEdit.setMinHeight(0);
                chatHolder.messageEdit.setMaxLines(4);
                chatHolder.messageEdit.setLayoutParams(editParams);
                LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
                buttonParams.setMargins(0, 8, 0, 8);
                chatHolder.editButtons.setLayoutParams(buttonParams);
                chatHolder.editButtons.setVisibility(View.VISIBLE);
                chatHolder.starIcon.setVisibility(message.isStarred() ? View.VISIBLE : View.GONE);
            } else {
                chatHolder.messageText.setVisibility(View.VISIBLE);
                chatHolder.messageEdit.setVisibility(View.GONE);
                chatHolder.editButtons.setVisibility(View.GONE);
                chatHolder.starIcon.setVisibility(message.isStarred() ? View.VISIBLE : View.GONE);
                String messageText = message.getText();
                if (query != null && !query.isEmpty()) {
                    SpannableString spannable = new SpannableString(messageText);
                    String lowerText = messageText.toLowerCase(Locale.getDefault());
                    String lowerQuery = query.toLowerCase(Locale.getDefault());
                    int index = 0;
                    while ((index = lowerText.indexOf(lowerQuery, index)) != -1) {
                        spannable.setSpan(
                                new BackgroundColorSpan(Color.YELLOW),
                                index,
                                index + query.length(),
                                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                        );
                        index += query.length();
                    }
                    chatHolder.messageText.setText(spannable);
                } else {
                    chatHolder.messageText.setText(messageText);
                }
            }

            chatHolder.messageTime.setText(timeFormat.format(new Date(message.getTimestamp())));

            LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) messageContainer.getLayoutParams();
            params.width = LinearLayout.LayoutParams.WRAP_CONTENT;
            messageContainer.setMinimumWidth((int) (160 * context.getResources().getDisplayMetrics().density)); // 160dp
            messageContainer.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            if (messageContainer.getMeasuredWidth() > maxMessageWidth) {
                params.width = maxMessageWidth;
            }
            messageContainer.setLayoutParams(params);

            chatHolder.saveButton.setOnClickListener(v -> {
                String newText = chatHolder.messageEdit.getText().toString().trim();
                if (!newText.isEmpty()) {
                    message.setText(newText);
                    executor.execute(() -> {
                        chatDao.updateMessage(message.id, newText, message.getSender(), message.isStarred());
                        if (updateListener != null) {
                            new Handler(Looper.getMainLooper()).post(() -> updateListener.onMessagesUpdated());
                        }
                    });
                }
                editingMessageId = -1;
                notifyItemChanged(position);
            });

            chatHolder.cancelButton.setOnClickListener(v -> {
                editingMessageId = -1;
                notifyItemChanged(position);
            });

            chatHolder.itemView.setOnClickListener(v -> {
                if (editingMessageId == -1 && onMessageClickListener != null) {
                    onMessageClickListener.accept(message);
                }
            });

            chatHolder.itemView.setOnLongClickListener(v -> {
                if (editingMessageId != -1) return true;
                PopupMenu popup = new PopupMenu(context, chatHolder.messageContainer);
                if (isStarredMode) {
                    // Only show Unstar option in StarredMessagesActivity
                    popup.getMenu().add(0, 3, 0, "Unstar");
                } else {
                    // Show all options in ChatActivity
                    popup.getMenu().add(0, 1, 0, "Edit");
                    popup.getMenu().add(0, 2, 0, "Delete");
                    popup.getMenu().add(0, 3, 0, message.isStarred() ? "Unstar" : "Star");
                    popup.getMenu().add(0, 4, 0, "Switch");
                }
                popup.setOnMenuItemClickListener(item -> {
                    switch (item.getItemId()) {
                        case 1:
                            editingMessageId = message.id;
                            notifyItemChanged(position);
                            return true;
                        case 2:
                            new AlertDialog.Builder(context)
                                    .setTitle("Delete Message")
                                    .setMessage("Are you sure you want to delete this message?")
                                    .setPositiveButton("Delete", (dialog, which) -> {
                                        executor.execute(() -> {
                                            chatDao.deleteMessage(message.id);
                                            if (updateListener != null) {
                                                new Handler(Looper.getMainLooper()).post(() -> updateListener.onMessagesUpdated());
                                            }
                                        });
                                    })
                                    .setNegativeButton("Cancel", null)
                                    .show();
                            return true;
                        case 3:
                            message.setStarred(!message.isStarred());
                            executor.execute(() -> {
                                chatDao.updateStarred(message.id, message.isStarred());
                                if (updateListener != null) {
                                    new Handler(Looper.getMainLooper()).post(() -> updateListener.onMessagesUpdated());
                                }
                            });
                            notifyItemChanged(position);
                            return true;
                        case 4:
                            String newSender = message.getSender().equals("user") ? "contact" : "user";
                            int newPersonaId = newSender.equals("user") ? userPersonaId : contactPersonaId;
                            message.setSender(newSender);
                            message.personaId = newPersonaId;
                            executor.execute(() -> {
                                chatDao.updateChatMessage(message.id, message.getText(), newSender, message.isStarred());
                                chatDao.updateMessagePersonaId(message.id, newPersonaId);
                                if (updateListener != null) {
                                    new Handler(Looper.getMainLooper()).post(() -> updateListener.onMessagesUpdated());
                                }
                            });
                            return true;
                        default:
                            return false;
                    }
                });
                popup.show();
                return true;
            });
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    @Override
    public int getItemViewType(int position) {
        Object item = items.get(position);
        if (item instanceof String) {
            try {
                dateFormat.parse((String) item);
                return VIEW_TYPE_DATE_HEADER;
            } catch (Exception e) {
                return VIEW_TYPE_CONTACT_HEADER;
            }
        } else if (item instanceof CallRecord) {
            return VIEW_TYPE_CALL_HEADER;
        }
        ChatMessage message = (ChatMessage) item;
        if (isStarredMode) {
            boolean isUserMessage = message.getSender().equals("user");
            Log.d("ChatAdapter", "Starred mode: Message id=" + message.id + ", sender=" + message.getSender() +
                    ", layout=" + (isUserMessage ? "item_chat_left" : "item_chat_right"));
            return isUserMessage ? R.layout.item_chat_left : R.layout.item_chat_right;
        }
        // Normal mode: use persona IDs
        int currentPersonaId = currentPersona.equals("user") ? userPersonaId : contactPersonaId;
        boolean isCurrentPersonaMessage = message.personaId == currentPersonaId;
        Log.d("ChatAdapter", "Message id=" + message.id + ", personaId=" + message.personaId +
                ", currentPersona=" + currentPersona + ", currentPersonaId=" + currentPersonaId +
                ", isCurrentPersonaMessage=" + isCurrentPersonaMessage +
                ", layout=" + (isCurrentPersonaMessage ? "item_chat_right" : "item_chat_left"));
        return isCurrentPersonaMessage ? R.layout.item_chat_right : R.layout.item_chat_left;
    }

    public void updateMessagesWithHeaders(List<Object> newItems, String currentPersona, String query) {
        this.currentPersona = currentPersona;
        this.query = query != null ? query : "";
        this.items.clear();
        this.items.addAll(newItems);
        editingMessageId = -1;

        executor.execute(() -> {
            personaCache.clear();
            List<Integer> personaIds = new ArrayList<>();
            for (Object item : newItems) {
                if (item instanceof ChatMessage) {
                    int pid = ((ChatMessage) item).personaId;
                    if (!personaCache.containsKey(pid)) {
                        personaIds.add(pid);
                    }
                }
            }
            if (!personaIds.isEmpty()) {
                List<Persona> personas = chatDao.getPersonasByIds(personaIds);
                for (Persona p : personas) {
                    personaCache.put(p.id, p);
                }
            }
            new Handler(Looper.getMainLooper()).post(() -> {
                notifyDataSetChanged();
                Log.d("ChatAdapter", "Updated items: count=" + newItems.size() + ", currentPersona=" + currentPersona +
                        ", query=" + query + ", cachedPersonas=" + personaCache.size());
            });
        });
    }

    public void updateMessages(List<ChatMessage> messages) {
        items.clear();
        if (!messages.isEmpty()) {
            String lastDate = null;
            for (ChatMessage message : messages) {
                String messageDate = dateFormat.format(new Date(message.getTimestamp()));
                if (!messageDate.equals(lastDate)) {
                    items.add(messageDate);
                    lastDate = messageDate;
                }
                items.add(message);
            }
        }
        editingMessageId = -1;
        notifyDataSetChanged();
    }

    public int getAdapterPositionForMessage(int messageIndex) {
        int adapterPosition = 0;
        int messageCount = 0;
        for (Object item : items) {
            if (item instanceof ChatMessage) {
                if (messageCount == messageIndex) {
                    return adapterPosition;
                }
                messageCount++;
            }
            adapterPosition++;
        }
        return -1;
    }

    static class ChatViewHolder extends RecyclerView.ViewHolder {
        TextView messageText;
        EditText messageEdit;
        TextView messageTime;
        ImageView starIcon;
        Button cancelButton;
        Button saveButton;
        LinearLayout editButtons;
        LinearLayout messageContainer;

        ChatViewHolder(View view) {
            super(view);
            messageText = view.findViewById(R.id.messageText);
            messageEdit = view.findViewById(R.id.messageEdit);
            messageTime = view.findViewById(R.id.messageTime);
            starIcon = view.findViewById(R.id.starIcon);
            cancelButton = view.findViewById(R.id.cancelButton);
            saveButton = view.findViewById(R.id.saveButton);
            editButtons = view.findViewById(R.id.editButtons);
            messageContainer = view.findViewById(R.id.messageContainer);
        }
    }

    static class DateHeaderViewHolder extends RecyclerView.ViewHolder {
        TextView dateHeaderText;

        DateHeaderViewHolder(View view) {
            super(view);
            dateHeaderText = view.findViewById(R.id.dateHeaderText);
        }
    }

    static class ContactHeaderViewHolder extends RecyclerView.ViewHolder {
        TextView contactNameText;

        ContactHeaderViewHolder(View view) {
            super(view);
            contactNameText = view.findViewById(R.id.contactNameText);
        }
    }

    static class CallHeaderViewHolder extends RecyclerView.ViewHolder {
        TextView callHeaderText;

        CallHeaderViewHolder(View view) {
            super(view);
            callHeaderText = view.findViewById(R.id.callHeaderText);
        }
    }
}