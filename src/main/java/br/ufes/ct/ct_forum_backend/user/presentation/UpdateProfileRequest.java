package br.ufes.ct.ct_forum_backend.user.presentation;

import br.ufes.ct.ct_forum_backend.user.application.ProfileField;
import br.ufes.ct.ct_forum_backend.user.application.UpdateProfileCommand;
import br.ufes.ct.ct_forum_backend.user.application.UserValidationException;
import tools.jackson.databind.JsonNode;

public class UpdateProfileRequest {

	private String name;
	private String photoUrl;
	private String pronouns;
	private String bio;
	private boolean nameProvided;
	private boolean photoUrlProvided;
	private boolean pronounsProvided;
	private boolean bioProvided;

	public String getName() {
		return name;
	}

	public void setName(JsonNode name) {
		this.name = textValue("name", name);
		this.nameProvided = true;
	}

	public String getPhotoUrl() {
		return photoUrl;
	}

	public void setPhotoUrl(JsonNode photoUrl) {
		this.photoUrl = textValue("photoUrl", photoUrl);
		this.photoUrlProvided = true;
	}

	public String getPronouns() {
		return pronouns;
	}

	public void setPronouns(JsonNode pronouns) {
		this.pronouns = textValue("pronouns", pronouns);
		this.pronounsProvided = true;
	}

	public String getBio() {
		return bio;
	}

	public void setBio(JsonNode bio) {
		this.bio = textValue("bio", bio);
		this.bioProvided = true;
	}

	public UpdateProfileCommand toCommand() {
		return new UpdateProfileCommand(
				field(nameProvided, name),
				field(photoUrlProvided, photoUrl),
				field(pronounsProvided, pronouns),
				field(bioProvided, bio));
	}

	private static ProfileField field(boolean provided, String value) {
		if (!provided) {
			return ProfileField.omitted();
		}
		return ProfileField.provided(value);
	}

	private static String textValue(String fieldName, JsonNode node) {
		if (node == null || node.isNull()) {
			return null;
		}
		if (!node.isTextual()) {
			throw new UserValidationException(fieldName, "INVALID_TYPE");
		}
		return node.textValue();
	}
}
