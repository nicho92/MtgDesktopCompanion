package org.magic.api.decksniffer.impl;

import static org.magic.services.tools.MTG.getEnabledPlugin;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.commons.lang3.StringUtils;
import org.magic.api.beans.MTGCard;
import org.magic.api.beans.MTGDeck;
import org.magic.api.beans.technical.RetrievableDeck;
import org.magic.api.interfaces.MTGCardsProvider;
import org.magic.api.interfaces.abstracts.AbstractDeckSniffer;
import org.magic.services.MTGConstants;
import org.magic.services.network.MTGHttpClient;
import org.magic.services.network.URLTools;
import org.magic.services.tools.UITools;

import com.google.gson.JsonElement;

public class AetherhubDeckSniffer extends AbstractDeckSniffer {

	private final MTGHttpClient httpclient;
	private final Map<String, String> formats;
	private static final String postReqData = "{\"draw\":1,\"columns\":[{\"data\":\"name\",\"name\":\"name\",\"searchable\":true,\"orderable\":false,\"search\":{\"value\":\"\",\"regex\":false}},{\"data\":\"color\",\"name\":\"color\",\"searchable\":true,\"orderable\":false,\"search\":{\"value\":\"\",\"regex\":false}},{\"data\":\"tags\",\"name\":\"tags\",\"searchable\":true,\"orderable\":false,\"search\":{\"value\":\"\",\"regex\":false}},{\"data\":\"rarity\",\"name\":\"rarity\",\"searchable\":true,\"orderable\":false,\"search\":{\"value\":\"\",\"regex\":false}},{\"data\":\"price\",\"name\":\"price\",\"searchable\":true,\"orderable\":false,\"search\":{\"value\":\"\",\"regex\":false}},{\"data\":\"views\",\"name\":\"views\",\"searchable\":true,\"orderable\":true,\"search\":{\"value\":\"\",\"regex\":false}},{\"data\":\"exports\",\"name\":\"exports\",\"searchable\":true,\"orderable\":true,\"search\":{\"value\":\"\",\"regex\":false}},{\"data\":\"updated\",\"name\":\"updated\",\"searchable\":true,\"orderable\":true,\"search\":{\"value\":\"7\",\"regex\":false}},{\"data\":\"updatedhidden\",\"name\":\"updatedhidden\",\"searchable\":false,\"orderable\":true,\"search\":{\"value\":\"\",\"regex\":false}},{\"data\":\"popularity\",\"name\":\"popularity\",\"searchable\":false,\"orderable\":true,\"search\":{\"value\":\"\",\"regex\":false}}],\"order\":[{\"column\":9,\"dir\":\"desc\"}],\"start\":0,\"length\":40,\"search\":{\"value\":\"\",\"regex\":false}}";
	private static final String uriPost = "https://aetherhub.com/Meta/FetchMetaListAdv";

	public AetherhubDeckSniffer() {

		formats = new HashMap<>();
		formats.put("All", "");
		formats.put("Standard", "?formatId=1");
		formats.put("Modern", "?formatId=2");
		formats.put("Commander", "?formatId=3");
		formats.put("Legacy", "?formatId=4");
		formats.put("Vintage", "?formatId=5");

		formats.put("Commander 1vs1", "?formatId=7");
		formats.put("Frontier", "?formatId=8");
		formats.put("Pauper", "?formatId=9");
		formats.put("Brawl", "?formatId=10");
		formats.put("Limited", "?formatId=11");

		formats.put("MTGA Events Decks", "?formatId=13");
		formats.put("MTG Arena Standard", "?formatId=14");
		formats.put("Other", "?formatId=15");
		formats.put("MTGA Historic", "?formatId=16");
		formats.put("Pioneer", "?formatId=17");

		httpclient = URLTools.newClient();

	}

	@Override
	public boolean equals(Object obj) {

		if (obj == null) {
		    return false;
		}

		return hashCode() == obj.hashCode();
	}

	@Override
	public int hashCode() {
		return (getType() + getName()).hashCode();
	}

	@Override
	public String[] listFilter() {
		return formats.keySet().toArray(new String[formats.keySet().size()]);
	}

	boolean sideboard = false;


	@Override
	public MTGDeck getDeck(RetrievableDeck info) throws IOException {

		final String uri = "https://aetherhub.com/Deck/FetchDeckExport?deckId=" + info.getUrl().getQuery().replace("id=", "");
		final var data = URLTools.extractAsJson(uri).getAsString();

		final MTGDeck deck = info.toBaseDeck();
		sideboard = false;

		data.lines().forEach(s -> {
			final String line = s.trim();

			if (line.startsWith("Sideboard") || line.startsWith("Maybeboard")) {
				sideboard = true;
			} else if (!StringUtils.isBlank(line) && !line.equals("Deck")) {

				final var entry = parseString(line);
				try {
					final var mc = getEnabledPlugin(MTGCardsProvider.class).searchCardByName(entry.getKey(), null, true)
							.get(0);
					notify(mc);
					if (sideboard) {
					    deck.getSideBoard().put(mc, entry.getValue());
					} else {
					    deck.getMain().put(mc, entry.getValue());
					}
				} catch (final Exception _) {
					logger.error("couldn't not find {}", entry.getKey());
				}
			}
		});
		return deck;
	}

	@Override
	public List<RetrievableDeck> getDeckList(String filter, MTGCard mc) throws IOException {
		final var list = new ArrayList<RetrievableDeck>();
		final var headers = new HashMap<String, String>();
		headers.put(URLTools.CONTENT_TYPE, URLTools.HEADER_JSON);
		headers.put(URLTools.ACCEPT, "application/json, text/javascript, */*; q=0.01");
		headers.put(URLTools.ACCEPT_ENCODING, "gzip, deflate, br, zstd");
		headers.put(URLTools.ACCEPT_LANGUAGE, "fr-FR,fr;q=0.9,en-US;q=0.8,en;q=0.7");
		headers.put(URLTools.USER_AGENT, MTGConstants.USER_AGENT);
		headers.put(URLTools.ORIGIN, "https://aetherhub.com");
		headers.put(URLTools.REFERER, "https://aetherhub.com/Decks/Traditional-Standard");
		headers.put("x-requested-with", "XMLHttpRequest");
		headers.putAll(URLTools.createSecHeaders());


		httpclient.doGet("https://aetherhub.com/Decks/Traditional-Standard/");

		final var ret = httpclient.doPost(uriPost + formats.get(filter), URLTools.toJson(postReqData), headers);

		logger.debug(ret);
		final var el = ret.getAsJsonObject();
		final var arr = el.get("metadecks").getAsJsonArray();

		for (final JsonElement je : arr) {
			final var d = new RetrievableDeck();
			d.setAuthor(je.getAsJsonObject().get("username").getAsString());
			d.setName(je.getAsJsonObject().get("name").getAsString());
			d.setDescription(
					UITools.formatDate(Instant.ofEpochMilli(je.getAsJsonObject().get("updated").getAsLong() / 1000)));

			final var colors = je.getAsJsonObject().get("color").getAsJsonArray();
			final var temp = new StringBuilder();
			if (colors.get(0).getAsInt() > 0) {
				temp.append("{W}");
			}
			if (colors.get(1).getAsInt() > 0) {
				temp.append("{U}");
			}
			if (colors.get(2).getAsInt() > 0) {
				temp.append("{B}");
			}
			if (colors.get(3).getAsInt() > 0) {
				temp.append("{R}");
			}
			if (colors.get(4).getAsInt() > 0) {
				temp.append("{G}");
			}
			d.setColor(temp.toString());

			try {
				d.setUrl(new URI("https://aetherhub.com/Deck/Public?id=" + je.getAsJsonObject().get("id").getAsInt()));
			} catch (final URISyntaxException e) {
				logger.error(e);
			}

			list.add(d);
		}
		return list;
	}

	@Override
	public String getName() {
		return "Aetherhub";
	}

	@Override
	public STATUT getStatut() {
		return STATUT.BUGGED;
	}

	@Override
	public String getVersion() {
		return "0.3";
	}

}
