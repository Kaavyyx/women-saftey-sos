package com.example.safetysos;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

public class ContactActivity extends AppCompatActivity {
    private EditText etName, etPhone;
    private Button btnAddContact;
    private RecyclerView recyclerView;
    private ContactAdapter adapter;
    private List<JSONObject> contactList = new ArrayList<>();
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_contact);

        etName = findViewById(R.id.contactName);
        etPhone = findViewById(R.id.contactPhone);
        btnAddContact = findViewById(R.id.btnAddContact);
        recyclerView = findViewById(R.id.contactsRecyclerView);
        
        prefs = getSharedPreferences("AppPrefs", MODE_PRIVATE);
        
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ContactAdapter();
        recyclerView.setAdapter(adapter);

        btnAddContact.setOnClickListener(v -> addContact());
        loadContacts();
    }

    private void loadContacts() {
        String token = prefs.getString("token", "");
        ApiClient.get("/contacts", token, new ApiClient.ApiCallback() {
            @Override
            public void onSuccess(String response) {
                try {
                    JSONArray arr = new JSONArray(response);
                    contactList.clear();
                    for (int i = 0; i < arr.length(); i++) {
                        contactList.add(arr.getJSONObject(i));
                    }
                    runOnUiThread(() -> adapter.notifyDataSetChanged());
                } catch (JSONException e) {
                    onFailure("Error parsing contacts");
                }
            }

            @Override
            public void onFailure(String error) {
                runOnUiThread(() -> Toast.makeText(ContactActivity.this, "Failed to load contacts: " + error, Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void addContact() {
        String name = etName.getText().toString().trim();
        String phone = etPhone.getText().toString().trim();

        if (name.isEmpty() || phone.isEmpty()) {
            Toast.makeText(this, "Please enter name and phone", Toast.LENGTH_SHORT).show();
            return;
        }

        if (phone.length() < 10) {
            Toast.makeText(this, "Please enter a valid 10-digit phone number", Toast.LENGTH_SHORT).show();
            return;
        }

        JSONObject json = new JSONObject();
        try {
            json.put("name", name);
            json.put("phone", phone);
        } catch (JSONException e) {
            e.printStackTrace();
        }

        String token = prefs.getString("token", "");
        ApiClient.post("/contacts", json, token, new ApiClient.ApiCallback() {
            @Override
            public void onSuccess(String response) {
                runOnUiThread(() -> {
                    Toast.makeText(ContactActivity.this, "Contact added", Toast.LENGTH_SHORT).show();
                    etName.setText("");
                    etPhone.setText("");
                    loadContacts();
                });
            }

            @Override
            public void onFailure(String error) {
                runOnUiThread(() -> Toast.makeText(ContactActivity.this, "Failed to add contact: " + error, Toast.LENGTH_SHORT).show());
            }
        });
    }

    private class ContactAdapter extends RecyclerView.Adapter<ContactAdapter.ViewHolder> {
        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(android.R.layout.simple_list_item_2, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            try {
                JSONObject contact = contactList.get(position);
                holder.text1.setText(contact.getString("name"));
                holder.text2.setText(contact.getString("phone"));
                
                holder.itemView.setOnLongClickListener(v -> {
                    deleteContact(contact.optInt("id"));
                    return true;
                });
            } catch (JSONException e) {
                e.printStackTrace();
            }
        }

        @Override
        public int getItemCount() {
            return contactList.size();
        }

        class ViewHolder extends RecyclerView.ViewHolder {
            TextView text1, text2;
            ViewHolder(View itemView) {
                super(itemView);
                text1 = itemView.findViewById(android.R.id.text1);
                text2 = itemView.findViewById(android.R.id.text2);
            }
        }
    }

    private void deleteContact(int contactId) {
        String token = prefs.getString("token", "");
        ApiClient.delete("/contacts/" + contactId, token, new ApiClient.ApiCallback() {
            @Override
            public void onSuccess(String response) {
                runOnUiThread(() -> {
                    Toast.makeText(ContactActivity.this, "Contact deleted", Toast.LENGTH_SHORT).show();
                    loadContacts();
                });
            }

            @Override
            public void onFailure(String error) {
                runOnUiThread(() -> Toast.makeText(ContactActivity.this, "Failed to delete contact: " + error, Toast.LENGTH_SHORT).show());
            }
        });
    }
}
