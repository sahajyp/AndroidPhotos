package edu.rutgers.androidphotos;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int PICK_IMAGE_REQUEST = 77;
    private static final String PREFS = "photos_data";
    private static final String KEY_ALBUMS = "albums";
    private static final String PERSON = "person";
    private static final String LOCATION = "location";

    private final ArrayList<Album> albums = new ArrayList<>();
    private int currentAlbumIndex = -1;
    private int currentPhotoIndex = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        loadData();
        showHomeScreen();
    }

    private void showHomeScreen() {
        setContentView(R.layout.activity_home);
        RecyclerView recycler = findViewById(R.id.albumRecycler);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(new AlbumAdapter());

        Button addAlbumButton = findViewById(R.id.addAlbumButton);
        Button searchButton = findViewById(R.id.searchButton);

        addAlbumButton.setOnClickListener(v -> showAlbumNameDialog("Create Album", "", name -> {
            if (name.isEmpty()) {
                toast("Album name cannot be empty.");
                return;
            }
            if (findAlbumByName(name) != -1) {
                toast("An album with that name already exists.");
                return;
            }
            albums.add(new Album(name));
            saveData();
            showHomeScreen();
        }));

        searchButton.setOnClickListener(v -> showSearchScreen());
    }

    private void showAlbumScreen(int albumIndex) {
        if (albumIndex < 0 || albumIndex >= albums.size()) {
            showHomeScreen();
            return;
        }
        currentAlbumIndex = albumIndex;
        setContentView(R.layout.activity_album);

        Album album = albums.get(albumIndex);
        TextView title = findViewById(R.id.albumTitleText);
        title.setText(album.name);

        Button backButton = findViewById(R.id.backHomeButton);
        Button addPhotoButton = findViewById(R.id.addPhotoButton);
        RecyclerView recycler = findViewById(R.id.photoRecycler);

        recycler.setLayoutManager(new GridLayoutManager(this, 2));
        recycler.setAdapter(new PhotoAdapter(album.photos, photoIndex -> showPhotoScreen(albumIndex, photoIndex)));

        backButton.setOnClickListener(v -> showHomeScreen());
        addPhotoButton.setOnClickListener(v -> pickImageFromDevice());
    }

    private void showPhotoScreen(int albumIndex, int photoIndex) {
        if (albumIndex < 0 || albumIndex >= albums.size()) {
            showHomeScreen();
            return;
        }
        Album album = albums.get(albumIndex);
        if (photoIndex < 0 || photoIndex >= album.photos.size()) {
            showAlbumScreen(albumIndex);
            return;
        }

        currentAlbumIndex = albumIndex;
        currentPhotoIndex = photoIndex;
        setContentView(R.layout.activity_photo);

        Photo photo = album.photos.get(photoIndex);
        TextView title = findViewById(R.id.photoTitleText);
        ImageView image = findViewById(R.id.fullImage);
        TextView tags = findViewById(R.id.tagsText);

        title.setText(album.name + "  (" + (photoIndex + 1) + " of " + album.photos.size() + ")");
        image.setImageURI(Uri.parse(photo.uri));
        tags.setText(photo.tagsAsText());

        Button prevButton = findViewById(R.id.prevButton);
        Button nextButton = findViewById(R.id.nextButton);
        Button backAlbumButton = findViewById(R.id.backAlbumButton);
        Button addTagButton = findViewById(R.id.addTagButton);
        Button deleteTagButton = findViewById(R.id.deleteTagButton);
        Button movePhotoButton = findViewById(R.id.movePhotoButton);
        Button deletePhotoButton = findViewById(R.id.deletePhotoButton);

        prevButton.setOnClickListener(v -> showPhotoScreen(albumIndex, Math.max(0, photoIndex - 1)));
        nextButton.setOnClickListener(v -> showPhotoScreen(albumIndex, Math.min(album.photos.size() - 1, photoIndex + 1)));
        backAlbumButton.setOnClickListener(v -> showAlbumScreen(albumIndex));
        addTagButton.setOnClickListener(v -> showAddTagDialog(albumIndex, photoIndex));
        deleteTagButton.setOnClickListener(v -> showDeleteTagDialog(albumIndex, photoIndex));
        movePhotoButton.setOnClickListener(v -> showMovePhotoDialog(albumIndex, photoIndex));
        deletePhotoButton.setOnClickListener(v -> confirm("Remove this photo from the album?", () -> {
            album.photos.remove(photoIndex);
            saveData();
            showAlbumScreen(albumIndex);
        }));
    }

    private void showSearchScreen() {
        setContentView(R.layout.activity_search);

        Spinner type1 = findViewById(R.id.typeSpinner1);
        Spinner type2 = findViewById(R.id.typeSpinner2);
        Spinner mode = findViewById(R.id.modeSpinner);
        AutoCompleteTextView value1 = findViewById(R.id.valueEdit1);
        AutoCompleteTextView value2 = findViewById(R.id.valueEdit2);
        Button run = findViewById(R.id.runSearchButton);
        Button back = findViewById(R.id.backFromSearchButton);
        RecyclerView recycler = findViewById(R.id.searchRecycler);

        ArrayAdapter<String> typeAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, new String[]{PERSON, LOCATION});
        ArrayAdapter<String> modeAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, new String[]{"AND", "OR"});
        type1.setAdapter(typeAdapter);
        type2.setAdapter(typeAdapter);
        mode.setAdapter(modeAdapter);

        recycler.setLayoutManager(new GridLayoutManager(this, 2));
        recycler.setAdapter(new PhotoAdapter(new ArrayList<>(), ignored -> { }));

        setupAutoComplete(value1, type1);
        setupAutoComplete(value2, type2);

        run.setOnClickListener(v -> {
            String t1 = type1.getSelectedItem().toString();
            String t2 = type2.getSelectedItem().toString();
            String v1 = value1.getText().toString().trim();
            String v2 = value2.getText().toString().trim();
            String join = mode.getSelectedItem().toString();

            if (v1.isEmpty() && v2.isEmpty()) {
                toast("Enter at least one tag value.");
                return;
            }

            ArrayList<Photo> matches = searchPhotos(t1, v1, t2, v2, join);
            recycler.setAdapter(new PhotoAdapter(matches, index -> showReadOnlySearchPhoto(matches, index)));
            toast(matches.size() + " matching photo(s).");
        });

        back.setOnClickListener(v -> showHomeScreen());
    }

    private void showReadOnlySearchPhoto(ArrayList<Photo> matches, int index) {
        if (index < 0 || index >= matches.size()) {
            showSearchScreen();
            return;
        }
        setContentView(R.layout.activity_photo);
        Photo photo = matches.get(index);

        ((TextView) findViewById(R.id.photoTitleText)).setText("Search Result " + (index + 1) + " of " + matches.size());
        ((ImageView) findViewById(R.id.fullImage)).setImageURI(Uri.parse(photo.uri));
        ((TextView) findViewById(R.id.tagsText)).setText(photo.tagsAsText());

        findViewById(R.id.prevButton).setOnClickListener(v -> showReadOnlySearchPhoto(matches, Math.max(0, index - 1)));
        findViewById(R.id.nextButton).setOnClickListener(v -> showReadOnlySearchPhoto(matches, Math.min(matches.size() - 1, index + 1)));
        ((Button) findViewById(R.id.backAlbumButton)).setText("Search");
        findViewById(R.id.backAlbumButton).setOnClickListener(v -> showSearchScreen());
        findViewById(R.id.addTagButton).setVisibility(View.GONE);
        findViewById(R.id.deleteTagButton).setVisibility(View.GONE);
        findViewById(R.id.movePhotoButton).setVisibility(View.GONE);
        findViewById(R.id.deletePhotoButton).setVisibility(View.GONE);
    }

    private void pickImageFromDevice() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, PICK_IMAGE_REQUEST);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == PICK_IMAGE_REQUEST && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();

            try {
                getContentResolver().takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                );
            } catch (SecurityException ignored) {
                // If Android does not allow persistent permission for this source,
                // the app can still use the image during the current session.
            }

            Album currentAlbum = albums.get(currentAlbumIndex);
            String selectedUri = uri.toString();

            for (Photo existingPhoto : currentAlbum.photos) {
                if (existingPhoto.uri.equals(selectedUri)) {
                    toast("This photo is already in this album.");
                    showAlbumScreen(currentAlbumIndex);
                    return;
                }
            }

            currentAlbum.photos.add(new Photo(selectedUri));
            saveData();
            showAlbumScreen(currentAlbumIndex);
        }
    }

    private void showAddTagDialog(int albumIndex, int photoIndex) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 20, 40, 0);

        Spinner typeSpinner = new Spinner(this);
        typeSpinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, new String[]{PERSON, LOCATION}));
        EditText valueInput = new EditText(this);
        valueInput.setHint("Tag value");
        layout.addView(typeSpinner);
        layout.addView(valueInput);

        new AlertDialog.Builder(this)
                .setTitle("Add Tag")
                .setView(layout)
                .setPositiveButton("Add", (dialog, which) -> {
                    String type = typeSpinner.getSelectedItem().toString();
                    String value = valueInput.getText().toString().trim();
                    if (value.isEmpty()) {
                        toast("Tag value cannot be empty.");
                        return;
                    }
                    Photo photo = albums.get(albumIndex).photos.get(photoIndex);
                    if (photo.hasTag(type, value)) {
                        toast("That tag already exists.");
                        return;
                    }
                    photo.tags.add(new Tag(type, value));
                    saveData();
                    showPhotoScreen(albumIndex, photoIndex);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showDeleteTagDialog(int albumIndex, int photoIndex) {
        Photo photo = albums.get(albumIndex).photos.get(photoIndex);
        if (photo.tags.isEmpty()) {
            toast("This photo has no tags.");
            return;
        }
        String[] choices = new String[photo.tags.size()];
        for (int i = 0; i < photo.tags.size(); i++) choices[i] = photo.tags.get(i).toString();

        new AlertDialog.Builder(this)
                .setTitle("Delete Tag")
                .setItems(choices, (dialog, which) -> {
                    photo.tags.remove(which);
                    saveData();
                    showPhotoScreen(albumIndex, photoIndex);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showMovePhotoDialog(int albumIndex, int photoIndex) {
        if (albums.size() < 2) {
            toast("Create another album before moving a photo.");
            return;
        }
        ArrayList<String> names = new ArrayList<>();
        ArrayList<Integer> indexes = new ArrayList<>();
        for (int i = 0; i < albums.size(); i++) {
            if (i != albumIndex) {
                names.add(albums.get(i).name);
                indexes.add(i);
            }
        }

        new AlertDialog.Builder(this)
                .setTitle("Move Photo To")
                .setItems(names.toArray(new String[0]), (dialog, which) -> {
                    Photo photo = albums.get(albumIndex).photos.remove(photoIndex);
                    albums.get(indexes.get(which)).photos.add(photo);
                    saveData();
                    showAlbumScreen(albumIndex);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private ArrayList<Photo> searchPhotos(String type1, String value1, String type2, String value2, String mode) {
        ArrayList<Photo> matches = new ArrayList<>();
        boolean hasFirst = !value1.isEmpty();
        boolean hasSecond = !value2.isEmpty();

        for (Album album : albums) {
            for (Photo photo : album.photos) {
                boolean m1 = hasFirst && photo.hasTagStartingWith(type1, value1);
                boolean m2 = hasSecond && photo.hasTagStartingWith(type2, value2);

                if (hasFirst && !hasSecond && m1) matches.add(photo.copy());
                else if (!hasFirst && hasSecond && m2) matches.add(photo.copy());
                else if (hasFirst && hasSecond && mode.equals("AND") && m1 && m2) matches.add(photo.copy());
                else if (hasFirst && hasSecond && mode.equals("OR") && (m1 || m2)) matches.add(photo.copy());
            }
        }
        return matches;
    }

    private void setupAutoComplete(AutoCompleteTextView textView, Spinner typeSpinner) {
        updateAutoCompleteAdapter(textView, typeSpinner.getSelectedItem() == null ? PERSON : typeSpinner.getSelectedItem().toString(), "");
        textView.setThreshold(1);
        textView.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateAutoCompleteAdapter(textView, typeSpinner.getSelectedItem().toString(), s.toString());
            }
            @Override public void afterTextChanged(Editable s) { }
        });
    }

    private void updateAutoCompleteAdapter(AutoCompleteTextView textView, String type, String prefix) {
        Set<String> values = new LinkedHashSet<>();
        String lowerPrefix = prefix.toLowerCase(Locale.ROOT);
        for (Album album : albums) {
            for (Photo photo : album.photos) {
                for (Tag tag : photo.tags) {
                    if (tag.type.equals(type) && tag.value.toLowerCase(Locale.ROOT).startsWith(lowerPrefix)) {
                        values.add(tag.value);
                    }
                }
            }
        }
        textView.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, new ArrayList<>(values)));
    }

    private void showAlbumNameDialog(String title, String initial, NameCallback callback) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(initial);
        input.setSelection(input.getText().length());
        input.setPadding(40, 20, 40, 0);

        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(input)
                .setPositiveButton("OK", (dialog, which) -> callback.onName(input.getText().toString().trim()))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirm(String message, Runnable action) {
        new AlertDialog.Builder(this)
                .setMessage(message)
                .setPositiveButton("Yes", (dialog, which) -> action.run())
                .setNegativeButton("No", null)
                .show();
    }

    private int findAlbumByName(String name) {
        for (int i = 0; i < albums.size(); i++) {
            if (albums.get(i).name.equalsIgnoreCase(name)) return i;
        }
        return -1;
    }

    private void saveData() {
        JSONArray albumArray = new JSONArray();
        try {
            for (Album album : albums) albumArray.put(album.toJson());
        } catch (JSONException e) {
            toast("Could not save data.");
        }
        SharedPreferences prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        prefs.edit().putString(KEY_ALBUMS, albumArray.toString()).apply();
    }

    private void loadData() {
        albums.clear();
        SharedPreferences prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String json = prefs.getString(KEY_ALBUMS, "[]");
        try {
            JSONArray albumArray = new JSONArray(json);
            for (int i = 0; i < albumArray.length(); i++) {
                albums.add(Album.fromJson(albumArray.getJSONObject(i)));
            }
        } catch (JSONException e) {
            albums.clear();
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onBackPressed() {
        if (currentAlbumIndex >= 0) {
            currentAlbumIndex = -1;
            currentPhotoIndex = -1;
            showHomeScreen();
        } else {
            super.onBackPressed();
        }
    }

    private interface NameCallback {
        void onName(String name);
    }

    private interface PhotoClickCallback {
        void onClick(int photoIndex);
    }

    private static class Album {
        String name;
        ArrayList<Photo> photos = new ArrayList<>();

        Album(String name) {
            this.name = name;
        }

        JSONObject toJson() throws JSONException {
            JSONObject obj = new JSONObject();
            obj.put("name", name);
            JSONArray photoArray = new JSONArray();
            for (Photo photo : photos) photoArray.put(photo.toJson());
            obj.put("photos", photoArray);
            return obj;
        }

        static Album fromJson(JSONObject obj) throws JSONException {
            Album album = new Album(obj.getString("name"));
            JSONArray photoArray = obj.getJSONArray("photos");
            for (int i = 0; i < photoArray.length(); i++) album.photos.add(Photo.fromJson(photoArray.getJSONObject(i)));
            return album;
        }
    }

    private static class Photo {
        String uri;
        ArrayList<Tag> tags = new ArrayList<>();

        Photo(String uri) {
            this.uri = uri;
        }

        boolean hasTag(String type, String value) {
            for (Tag tag : tags) {
                if (tag.type.equals(type) && tag.value.equalsIgnoreCase(value)) return true;
            }
            return false;
        }

        boolean hasTagStartingWith(String type, String value) {
            String lower = value.toLowerCase(Locale.ROOT);
            for (Tag tag : tags) {
                if (tag.type.equals(type) && tag.value.toLowerCase(Locale.ROOT).startsWith(lower)) return true;
            }
            return false;
        }

        String tagsAsText() {
            if (tags.isEmpty()) return "Tags: none";
            StringBuilder builder = new StringBuilder("Tags: ");
            for (int i = 0; i < tags.size(); i++) {
                if (i > 0) builder.append(", ");
                builder.append(tags.get(i));
            }
            return builder.toString();
        }

        Photo copy() {
            Photo copy = new Photo(uri);
            for (Tag tag : tags) copy.tags.add(new Tag(tag.type, tag.value));
            return copy;
        }

        JSONObject toJson() throws JSONException {
            JSONObject obj = new JSONObject();
            obj.put("uri", uri);
            JSONArray tagArray = new JSONArray();
            for (Tag tag : tags) tagArray.put(tag.toJson());
            obj.put("tags", tagArray);
            return obj;
        }

        static Photo fromJson(JSONObject obj) throws JSONException {
            Photo photo = new Photo(obj.getString("uri"));
            JSONArray tagArray = obj.getJSONArray("tags");
            for (int i = 0; i < tagArray.length(); i++) photo.tags.add(Tag.fromJson(tagArray.getJSONObject(i)));
            return photo;
        }
    }

    private static class Tag {
        String type;
        String value;

        Tag(String type, String value) {
            this.type = type;
            this.value = value;
        }

        @NonNull
        @Override
        public String toString() {
            return type + "=" + value;
        }

        JSONObject toJson() throws JSONException {
            JSONObject obj = new JSONObject();
            obj.put("type", type);
            obj.put("value", value);
            return obj;
        }

        static Tag fromJson(JSONObject obj) throws JSONException {
            return new Tag(obj.getString("type"), obj.getString("value"));
        }
    }

    private class AlbumAdapter extends RecyclerView.Adapter<AlbumAdapter.Holder> {
        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_album, parent, false);
            return new Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            Album album = albums.get(position);
            holder.name.setText(album.name);
            holder.count.setText(album.photos.size() + " photo(s)");
            holder.open.setOnClickListener(v -> showAlbumScreen(position));
            holder.rename.setOnClickListener(v -> showAlbumNameDialog("Rename Album", album.name, newName -> {
                if (newName.isEmpty()) {
                    toast("Album name cannot be empty.");
                    return;
                }
                int duplicateIndex = findAlbumByName(newName);
                if (duplicateIndex != -1 && duplicateIndex != position) {
                    toast("An album with that name already exists.");
                    return;
                }
                album.name = newName;
                saveData();
                showHomeScreen();
            }));
            holder.delete.setOnClickListener(v -> confirm("Delete album \"" + album.name + "\"?", () -> {
                albums.remove(position);
                saveData();
                showHomeScreen();
            }));
        }

        @Override
        public int getItemCount() {
            return albums.size();
        }

        class Holder extends RecyclerView.ViewHolder {
            TextView name;
            TextView count;
            Button open;
            Button rename;
            Button delete;

            Holder(@NonNull View itemView) {
                super(itemView);
                name = itemView.findViewById(R.id.albumNameText);
                count = itemView.findViewById(R.id.albumCountText);
                open = itemView.findViewById(R.id.openAlbumButton);
                rename = itemView.findViewById(R.id.renameAlbumButton);
                delete = itemView.findViewById(R.id.deleteAlbumButton);
            }
        }
    }

    private class PhotoAdapter extends RecyclerView.Adapter<PhotoAdapter.Holder> {
        private final ArrayList<Photo> photos;
        private final PhotoClickCallback callback;

        PhotoAdapter(ArrayList<Photo> photos, PhotoClickCallback callback) {
            this.photos = photos;
            this.callback = callback;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_photo_thumb, parent, false);
            return new Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            Photo photo = photos.get(position);
            holder.thumb.setImageURI(Uri.parse(photo.uri));
            holder.open.setOnClickListener(v -> callback.onClick(position));
            holder.thumb.setOnClickListener(v -> callback.onClick(position));
        }

        @Override
        public int getItemCount() {
            return photos.size();
        }

        class Holder extends RecyclerView.ViewHolder {
            ImageView thumb;
            Button open;

            Holder(@NonNull View itemView) {
                super(itemView);
                thumb = itemView.findViewById(R.id.thumbImage);
                open = itemView.findViewById(R.id.openPhotoButton);
            }
        }
    }
}
