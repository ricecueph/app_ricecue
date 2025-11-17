package com.example.ricecue;

import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class Infographics_Item extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
//        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_infographics_item);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        String name = getIntent().getStringExtra("NAME");
        String type = getIntent().getStringExtra("TYPE");

        LinearLayout backButton = findViewById(R.id.backButton);
        backButton.setOnClickListener(v -> finish());

        // Set the content based on the disease/insect
        setupContent(name, type);
    }

    private void setupContent(String name, String type) {
        ImageView mainImage = findViewById(R.id.mainImage);
        TextView titleText = findViewById(R.id.titleText);
        TextView descriptionText = findViewById(R.id.descriptionText);
        TextView symptomsText = findViewById(R.id.symptomsText);
        TextView conditionsText = findViewById(R.id.conditionsText);
        TextView preventionText = findViewById(R.id.preventionText);

        // Get condition section views
        LinearLayout conditionsSection = findViewById(R.id.conditionsSection);

        // Get related images container
        LinearLayout relatedImagesContainer = findViewById(R.id.relatedImagesContainer);

        titleText.setText(name);

        // Set content based on the name
        switch (name) {
            case "Brown Spot":
                mainImage.setImageResource(R.drawable.info_main_brownspot);
                descriptionText.setText("      Ang Brown Spot ay sakit sa palay na dulot ng halamang-singaw na Bipolaris oryzae. Nagdudulot ito ng mga kayumangging batik sa dahon ng palay na nagpapahina sa photosynthesis at nagpapababa ng ani.");
                symptomsText.setText("➤ Lumilitaw ang maliliit na bilog na batik na dilaw o kayumanggi\n➤ Maaaring pumulupot ang mga batik sa usbong at pahinaan ito\n➤ Ang mga dahon ay maaaring maging baluktot o may kakaibang hugis\n➤ Habang lumalala, ang mga batik ay lumalaki at nagiging pahaba o hugis bilog");
                conditionsText.setText("➤ Matagal na tagtuyot o kakulangan sa tubig\n➤ Kakulangan sa nutrisyon, lalo na sa nitrogen at potassium\n➤ Paggamit ng mga binhing galing sa tanim na may sakit\n➤ Sobrang init at mahalumigmig na panahon\n➤ Maduming palayan o hindi nalinis na mga natirang dayami at tangkay");
                preventionText.setText("➤ Maglagay ng tamang abono ayon sa pangangailangan ng lupa\n➤ Kung kulang sa silicon ang lupa, maglagay ng calcium silicate slag bago magtanim\n➤ Gumamit ng matibay o resistant na barayti ng palay\n➤ Gumamit ng fungicide bilang gamot sa binhi\n➤ Ibabad ang binhi sa mainit na tubig (53–54°C) sa loob ng 10 – 12 minuto bago itanim");
                conditionsSection.setVisibility(View.VISIBLE);
                setupRelatedImages(relatedImagesContainer, R.drawable.info_brownspot1, R.drawable.info_brownspot2, R.drawable.info_brownspot3, R.drawable.info_brownspot4);
                break;

            case "Bacterial Leaf Blight":
                mainImage.setImageResource(R.drawable.info_main_bacterial);
                descriptionText.setText("      Ang Bacterial Leaf Blight ay sakit sa palay na dulot ng bakterya na Xanthomonas oryzae pv. oryzae. Nagdudulot ito ng pagkalanta ng mga punla (seedlings) at pagdilaw o pagkatuyo ng mga dahon ng palay.");
                symptomsText.setText("➤ Panunuyo ng dahon na nag-uumpisa sa gilid o sa gitnang parte sa kahabaan ng dahon\n➤ Ang mga apektadong dahon ay nagiging kulay abo na berde at gumugulong paloob\n➤ Habang lumalala, nagiging dilaw hanggang kulay dayami at nalalanta\n➤ Pisilin ang ibabang bahagi ng punla, may lalabas na dilaw na likido (bacterial ooze)");
                conditionsText.setText("➤ Madaling kapitan na barayti (Susceptible)\n➤ Madaming damo ang palayan\n➤ Labis ang paggamit ng pataba\n➤ Nahawahang mga binhi\n➤ Maraming natirang mga pinag-gapasang bahagi sa palayan na nahawahan ng sakit\n➤ May presensya ng bakterya ng sakit sa tubig ng palayan o sa kanal ng irigasyon\n➤ Patuloy na matubig ang palayan");
                preventionText.setText("➤ Iwasan ang tubig-irigasyon mula sa ibang palayan\n➤ Magpasuri ng lupa at iwasan ang sobrang nitroheno\n➤ Huwag hayaang babad sa tubig ang punlaan at palayan\n➤ Maglinis ng palayan at alisin ang mga damo\n➤ Patuyuin ang palayan paminsan-minsan pag nagsisimula ang uhay\n➤ Maglagay ng copper-based fungicide ayon sa nakasaad sa label");
                conditionsSection.setVisibility(View.VISIBLE);
                setupRelatedImages(relatedImagesContainer, R.drawable.info_blb1, R.drawable.info_blb2, R.drawable.info_blb3, R.drawable.info_blb4);
                break;

            case "Sheath Blight":
                mainImage.setImageResource(R.drawable.info_main_sheath);
                descriptionText.setText("      Ang Sheath Blight ay isang sakit sa palay na sanhi ng halamang-singaw na Rhizoctonia solani. Umaatake ito sa palay sa anumang yugto ng pagtubo, mula sa pagtutubo ng suwi hanggang sa pagbubuo ng butil.");
                symptomsText.setText("➤ May lumalabas na bilog o pahabang batik (1–3 cm) na kulay berde o abo sa palupot ng dahon\n➤ Mabilis na dumadami at kumakalat ang mga batik pataas sa dahon\n➤ Ang mga batik ay nagiging di regular ang hugis, kulay abo-puti sa gitna at kayumanggi sa gilid\n➤ Hanapin ang mga maliit na itim na bilog (sclerotia) bilang palatandaan ng sakit");
                conditionsText.setText("➤ Sobrang kapal o dikit-dikit na pagtatanim\n➤ Labis na paggamit ng patabang nitrogen\n➤ Maraming damo sa paligid ng palayan\n➤ Palaging basa o matagal matuyo ang palayan\n➤ Paggamit ng mga binhing galing sa tanim na may sakit");
                preventionText.setText("➤ Gumamit ng tamang dami ng pataba ayon sa panahon ng pagtatanim\n➤ Iwasan ang siksik na pagtatanim at maglaan ng tamang pagitan\n➤ Alisin ang mga damo, lalo na sa gilid ng pilapil\n➤ Patuyuin o bawasan ang tubig sa palayan sa maagang bahagi ng pagtubo\n➤ Gumamit ng fungicide sa binhi bago itanim");
                conditionsSection.setVisibility(View.VISIBLE);
                setupRelatedImages(relatedImagesContainer, R.drawable.info_sheath1, R.drawable.info_sheath2, R.drawable.info_sheath3, R.drawable.info_sheath4);
                break;

            case "Blast":
                mainImage.setImageResource(R.drawable.info_main_blast);
                descriptionText.setText("      Ang Rice Blast ay sanhi ng halamang-singaw na Magnaporthe oryzae at maaaring umatake sa lahat ng parte ng palay na nasa ibabaw ng lupa. Isa ito sa mga karaniwang sakit na nakakapinsala sa ani ng palay.");
                symptomsText.setText("➤ Makikita ang mapuputi o kulay abo na berdeng batik na may madilim na berdeng gilid\n➤ Nagiging hugis pahaba o parang \"spindle\", kulay abo sa gitna at pula na kayumanggi sa gilid\n➤ May ilan ding batik na hugis diyamante, malapad sa gitna at matulis sa magkabilang dulo\n➤ Kapag lumaki at nagsama-sama ang mga batik, natutuyo at namamatay ang buong dahon");
                conditionsText.setText("➤ Madalas lumabas sa malamig at mahalumigmig na panahon\n➤ Madalas sa mga palayang hindi pantay ang pagkakapatubig\n➤ Labis na paggamit ng patabang mayaman sa nitrogen\n➤ Mahinang sirkulasyon ng hangin sa palayan\n➤ Paggamit ng binhing galing sa apektadong taniman");
                preventionText.setText("➤ Gumamit ng mga barayti ng palay na matibay o resistant sa sakit\n➤ Itanim nang maaga pagkatapos magsimula ang tag-ulan\n➤ Iwasan ang sobrang pataba\n➤ Panatilihing may tubig ang palayan\n➤ Kung kulang sa silicon ang lupa, maglagay ng patabang may silicon\n➤ Gumamit ng mga angkop na fungicide tulad ng triazole o strobilurin");
                conditionsSection.setVisibility(View.VISIBLE);
                setupRelatedImages(relatedImagesContainer, R.drawable.info_leafblast1, R.drawable.info_leafblast2, R.drawable.info_leafblast3, R.drawable.info_leafblast4);
                break;

            case "Tungro":
                mainImage.setImageResource(R.drawable.info_main_tungro);
                descriptionText.setText("      Ang Rice Tungro ay isang sakit sa palay na dulot ng virus at naipapasa ng green leafhopper (maliliit na berdeng insekto). Nagdudulot ito ng pagliit at paninilaw ng tanim. Isa ito sa mga pinakamasamang sakit sa palay na nakakaapekto sa ani.");
                symptomsText.setText("➤ Suriin ang mga dahon kung may paninilaw o pagbabago ng kulay\n➤ Mapapansin ang dilaw hanggang kulay orange na paninilaw mula sa dulo ng dahon\n➤ Ang mga apektadong dahon ay may batik-batik o guhit-guhit na itsura\n➤ Ang mga tanim ay mababa ang tangkad, huli mamulaklak, kaunti ang mga suwi\n➤ Ang mga butil ay madalas walang laman o bahagyang napuno");
                conditionsText.setText("➤ Pagtatanim ng madaling kapitan na barayti ng palay\n➤ Pag-iiwan ng mga natirang tanim o dayami (stubbles)\n➤ Hindi sabay-sabay na pagtatanim sa mga karatig na palayan\n➤ Sobra at tuloy-tuloy na paggamit ng matapang na insecticide");
                preventionText.setText("➤ Kapag tinamaan na ng tungro ang palay, hindi na ito nagagamot\n➤ Ang paggamit ng insecticide laban sa leafhopper ay kadalasang hindi sapat\n➤ Agad bungkalin o araruhin ang mga natirang tanim pagkatapos ng anihan\n➤ Iwasan ang hindi sabay-sabay na pagtatanim sa mga karatig na palayan");
                conditionsSection.setVisibility(View.VISIBLE);
                setupRelatedImages(relatedImagesContainer, R.drawable.info_tungro1, R.drawable.info_tungro2, R.drawable.info_tungro3, R.drawable.info_tungro4);
                break;

            // INSECTS - No conditions section
            case "White Stem Borer":
                mainImage.setImageResource(R.drawable.info_main_whitestem);
                descriptionText.setText("      Ang White Stem Borer (Scirpophaga innotata) ay isang gamu-gamo na peste na sumisira sa palay sa pamamagitan ng pagbutas sa tangkay at pagkain sa loob nito. Dahil dito, naaapektuhan ang pagdaloy ng sustansya ng halaman na nagdudulot ng \"deadheart\" sa batang yugto at \"whitehead\" sa panahon ng pamumulaklak.");
                symptomsText.setText("➤ Deadheart sa yugto ng paglago ng palay, ang gitnang dahon ay nanunuyo at kayang hilahin nang madali\n➤ Whitehead sa panahon ng pamumulaklak, ang mga tangkay na may butil ay nagiging maputi at walang laman\n➤ Makikita ang maliliit na butas sa tangkay at may mga dumi ng uod (frass) sa loob\n➤ Maaaring makita rin ang mga itlog ng uod malapit sa dulo ng dahon");
                preventionText.setText("➤ Sabay-sabay na pagtatanim upang maputol ang siklo ng peste\n➤ Pag-aararo at pagtatanggal ng mga pinag-ugatang tangkay matapos ang anihan\n➤ Pagpapataas ng tubig sa palayan upang mailubog ang mga itlog\n➤ Paggamit ng matibay na barayti ng palay laban sa peste\n➤ Pangalagaan ang mga kaibigang insekto tulad ng gagamba, putakti, at kulisap\n➤ Gumamit ng tamang pestisidyo kung malala na ang atake ng insekto");
                conditionsSection.setVisibility(View.GONE);
                setupRelatedImages(relatedImagesContainer, R.drawable.info_whitestem1, R.drawable.info_whitestem2, R.drawable.info_whitestem3, R.drawable.info_whitestem4);
                break;

            case "Rice Black Bug":
                mainImage.setImageResource(R.drawable.info_main_blackbug);
                descriptionText.setText("      Ang Rice Black Bug ay peste na sumisipsip ng katas ng palay, na nagdudulot ng paninilaw at pagkatuyo ng dahon, pati pagkakaroon ng \"deadheart\" at \"bugburn.\" Dahil dito, nagiging maliit, kaunti ang suwi, at mahina ang pamumunga ng palay.");
                symptomsText.setText("➤ Ang mga dahon ay nagiging dilaw, mapula-kayumanggi, o may mga batik na chlorotic\n➤ Bumaba ang bilang ng suwi at may mga tuyong bahagi ng palay (bugburn)\n➤ Ang mga tanim ay maliit at may maliit o hindi nabubuo na uhay\n➤ May deadheart — mga tuyong tangkay sa gitna ng halaman\n➤ Kapag hinila ang apektadong tanim at hindi natatanggal sa base, Black Bug ang sanhi");
                preventionText.setText("➤ Gumamit ng barayting matibay sa Black Bug\n➤ Alisin ang mga damo at patuyuin ang bukid matapos bungkalin\n➤ Magtanim ng mga barayti na sabay ang pagkahinog\n➤ Gumamit ng mercury bulb o ilaw bilang light trap\n➤ Pangalagaan ang mga natural na kalaban ng peste\n➤ Arahuhin agad ang bukid pagkatapos ng anihan");
                conditionsSection.setVisibility(View.GONE);
                setupRelatedImages(relatedImagesContainer, R.drawable.info_blackbug1, R.drawable.info_blackbug2, R.drawable.info_blackbug3, R.drawable.info_blackbug4);
                break;

            case "Yellow Stem Borer":
                mainImage.setImageResource(R.drawable.info_main_yellowstem);
                descriptionText.setText("      Ang Yellow Stem Borer (Scirpophaga incertulas) ay isa sa mga pangunahing peste ng palay sa Asya. Binubutas nito ang tangkay ng palay at kinakain ang loob, na nagdudulot ng malaking pagbaba ng ani.");
                symptomsText.setText("➤ May tuyong gitnang dahon (deadheart) sa batang palay dahil sa pagkain ng uod sa loob ng tangkay\n➤ Sa panahon ng pamumulaklak, may puting uhay (whitehead) na walang butil o laman\n➤ Pag binuksan ang tangkay, makikita ang dilaw-puting uod at mga dumi ng insekto (frass)\n➤ Ang mga itlog ay magkakapatong sa dahon at natatakpan ng dilaw na buhok");
                preventionText.setText("➤ Gumamit ng barayti ng palay na matibay o may resistensya sa peste\n➤ Sabay-sabay at sabayang magtanim sa inyong komunidad\n➤ Alisin at hugutin ang mga tangkay na may deadheart o whitehead\n➤ Bungkalin ang lupa pagkatapos ng anihan\n➤ Gumamit ng light trap upang mahuli ang mga gamu-gamo\n➤ Pangalagaan ang mga likas na kaaway ng peste tulad ng putakti, gagamba, at tutubi");
                conditionsSection.setVisibility(View.GONE);
                setupRelatedImages(relatedImagesContainer, R.drawable.info_yellowstem1, R.drawable.info_yellowstem2, R.drawable.info_yellowstem3, R.drawable.info_yellowstem4);
                break;

            case "Brown Planthopper":
                mainImage.setImageResource(R.drawable.info_main_brownplanthopper);
                descriptionText.setText("      Ang Brown Planthopper (Nilaparvata lugens) ay isang insekto na sumisipsip ng katas ng palay. Kapag marami ang hanip sa palayan, nagdudulot ito ng tuyong bahagi ng tanim o tinatawag na \"hopperburn\" na maaaring makasira sa buong taniman.");
                symptomsText.setText("➤ Ang mga dahon ay naninilaw hanggang sa tuluyang natutuyo\n➤ Ang mga tanim ay tuyot kahit may tubig sa palayan\n➤ May mga itim o kayumangging hanip sa ibabang bahagi ng halaman\n➤ Ang pinsala ay pangkat-pangkat o patchy, na kalaunan ay kumakalat sa buong palayan\n➤ Kadalasan, ang mga insekto ay nakatago sa likod ng tangkay");
                preventionText.setText("➤ Gumamit ng resistant na barayti ng palay laban sa hanip\n➤ Iwasan ang labis na paggamit ng abono (nitrogen)\n➤ Sabay-sabay magtanim sa inyong lugar\n➤ Tanggalin ang mga damo at natitirang tanim pagkatapos ng anihan\n➤ Iwasan ang labis na paggamit ng pestisidyo\n➤ Panatilihing tama ang patubig\n➤ Gumamit ng light trap para mabawasan ang populasyon ng hanip");
                conditionsSection.setVisibility(View.GONE);
                setupRelatedImages(relatedImagesContainer, R.drawable.info_brownplanthopper1, R.drawable.info_brownplanthopper2, R.drawable.info_brownplanthopper3, R.drawable.info_brownplanthopper4);
                break;

            case "Whiteback Planthopper":
                mainImage.setImageResource(R.drawable.info_main_whiteplanthopper);
                descriptionText.setText("      Ang Whiteback Planthopper (Sogatella furcifera) ay halos katulad ng brown planthopper, ngunit may puting guhit sa likod. Isa rin itong peste na sumisipsip ng katas ng palay at nagdudulot ng pagkasira at pagkakulang sa ani.");
                symptomsText.setText("➤ Ang mga dahon ng palay ay nananamlay, naninilaw, at natutuyo\n➤ May mga puting hanip na makikita sa likod ng tangkay o sa base ng halaman\n➤ Kadalasan, ang mga hanip ay nagtitipon sa ibabang bahagi ng tanim\n➤ Ang palayan ay mukhang tuyot at kalbo kahit may tubig pa sa lupa\n➤ Ang pinsala ay mabilis kumalat kung mainit at tuyo ang panahon");
                preventionText.setText("➤ Gumamit ng resistant na barayti ng palay laban sa whiteback planthopper\n➤ Sabay-sabay magtanim upang maputol ang pagdami ng peste\n➤ Panatilihin ang tamang abono at patubig sa palayan\n➤ Alisin ang mga damo at lumang tanim\n➤ Iwasan ang sobrang paggamit ng pestisidyo\n➤ Maglagay ng light trap para mamonitor ang dami ng hanip\n➤ Palakasin ang presensya ng natural enemies gaya ng gagamba, tutubi, at maliliit na wasps");
                conditionsSection.setVisibility(View.GONE);
                setupRelatedImages(relatedImagesContainer, R.drawable.info_whiteplanthopper1, R.drawable.info_whiteplanthopper2, R.drawable.info_whiteplanthopper3, R.drawable.info_whiteplanthopper4);
                break;

            case "Rice Bug":
                mainImage.setImageResource(R.drawable.info_main_ricebug);
                descriptionText.setText("      Ang Rice Bug ay peste na sumisipsip ng laman ng butil ng palay mula sa panahon ng pamumulaklak hanggang sa paglambot ng butil. Dahil dito, nagkakaroon ng walang laman o kulang sa laman na butil at pagbabago ng kulay ng palay.");
                symptomsText.setText("➤ Maliit o kulubot na butil\n➤ Deformed o may batik-batik na butil\n➤ Mga walang laman na butil\n➤ Tuwid o nakatayong uhay (erect panicles) dahil hindi nabuo ang mga butil");
                preventionText.setText("➤ Alisin ang mga damo sa palayan at paligid\n➤ Pantayin ang patubig at paglalagay ng pataba upang sabay-sabay tumubo at mamulaklak ang palay\n➤ Manghuli ng mga rice bug tuwing maagang umaga o hapon gamit ang net\n➤ Magmasid sa palayan mula pamumulaklak hanggang hard dough stage\n➤ Kung may higit sa 10 rice bug sa bawat 20 punong palay, kailangan na ng direktang pagkontrol");
                conditionsSection.setVisibility(View.GONE);
                setupRelatedImages(relatedImagesContainer, R.drawable.info_ricebug1, R.drawable.info_ricebug2, R.drawable.info_ricebug3, R.drawable.info_ricebug4);
                break;

            default:
                descriptionText.setText("Information not available.");
                symptomsText.setText("N/A");
                preventionText.setText("N/A");
                conditionsSection.setVisibility(View.GONE);
                setupRelatedImages(relatedImagesContainer, R.drawable.placeholder_square, R.drawable.placeholder_square, R.drawable.placeholder_square, R.drawable.placeholder_square);
                break;
        }
    }

    private void setupRelatedImages(LinearLayout container, int image1, int image2, int image3, int image4) {
        // Clear existing images
        container.removeAllViews();

        // Add four images
        addRelatedImage(container, image1);
        addRelatedImage(container, image2);
        addRelatedImage(container, image3);
        addRelatedImage(container, image4);
    }

    private void addRelatedImage(LinearLayout container, int imageResource) {
        // Create CardView
        CardView cardView = new CardView(this);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                dpToPx(100),
                dpToPx(100)
        );
        cardParams.setMarginEnd(dpToPx(12));
        cardView.setLayoutParams(cardParams);
        cardView.setRadius(dpToPx(8));
        cardView.setCardElevation(dpToPx(2));
        cardView.setClickable(true);
        cardView.setFocusable(true);

        // Create ImageView
        ImageView imageView = new ImageView(this);
        imageView.setLayoutParams(new CardView.LayoutParams(
                CardView.LayoutParams.MATCH_PARENT,
                CardView.LayoutParams.MATCH_PARENT
        ));
        imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        imageView.setImageResource(imageResource);

        // Add click listener to open full image
        cardView.setOnClickListener(v -> openFullImage(imageResource));

        // Add ImageView to CardView
        cardView.addView(imageView);

        // Add CardView to container
        container.addView(cardView);
    }

    private void openFullImage(int imageResource) {
        // Create dialog
        android.app.Dialog dialog = new android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        dialog.setContentView(R.layout.dialog_full_image);

        // Set up close button and image
        ImageView fullImage = dialog.findViewById(R.id.fullImage);
        ImageView closeButton = dialog.findViewById(R.id.closeButton);

        fullImage.setImageResource(imageResource);

        // Close dialog on click
        closeButton.setOnClickListener(v -> dialog.dismiss());
        fullImage.setOnClickListener(v -> dialog.dismiss());

        dialog.show();
    }

    private int dpToPx(int dp) {
        float density = getResources().getDisplayMetrics().density;
        return Math.round(dp * density);
    }
}