package ru.fsork.dto;

import java.util.Arrays;

/**
 * Возрастная группа участника: мужская (M) или женская (W) с указанной возрастной группой {@link AgeGroup}.
 */
public enum AgeGenderGroup {
  M10(Gender.MALE, AgeGroup.AGE_10),
  M12(Gender.MALE, AgeGroup.AGE_12),
  M14(Gender.MALE, AgeGroup.AGE_14),
  M16(Gender.MALE, AgeGroup.AGE_16),
  M18(Gender.MALE, AgeGroup.AGE_18),
  M20(Gender.MALE, AgeGroup.AGE_20),
  M21(Gender.MALE, AgeGroup.AGE_21),
  M21A(Gender.MALE, AgeGroup.AGE_21A),
  M35(Gender.MALE, AgeGroup.AGE_35),
  M40(Gender.MALE, AgeGroup.AGE_40),
  M45(Gender.MALE, AgeGroup.AGE_45),
  M50(Gender.MALE, AgeGroup.AGE_50),
  M55(Gender.MALE, AgeGroup.AGE_55),
  M60(Gender.MALE, AgeGroup.AGE_60),
  M65(Gender.MALE, AgeGroup.AGE_65),
  M70(Gender.MALE, AgeGroup.AGE_70),
  M75(Gender.MALE, AgeGroup.AGE_75),
  M80(Gender.MALE, AgeGroup.AGE_80),
  W10(Gender.FEMALE, AgeGroup.AGE_10),
  W12(Gender.FEMALE, AgeGroup.AGE_12),
  W14(Gender.FEMALE, AgeGroup.AGE_14),
  W16(Gender.FEMALE, AgeGroup.AGE_16),
  W18(Gender.FEMALE, AgeGroup.AGE_18),
  W20(Gender.FEMALE, AgeGroup.AGE_20),
  W21(Gender.FEMALE, AgeGroup.AGE_21),
  W21A(Gender.FEMALE, AgeGroup.AGE_21A),
  W35(Gender.FEMALE, AgeGroup.AGE_35),
  W40(Gender.FEMALE, AgeGroup.AGE_40),
  W45(Gender.FEMALE, AgeGroup.AGE_45),
  W50(Gender.FEMALE, AgeGroup.AGE_50),
  W55(Gender.FEMALE, AgeGroup.AGE_55),
  W60(Gender.FEMALE, AgeGroup.AGE_60),
  W65(Gender.FEMALE, AgeGroup.AGE_65),
  W70(Gender.FEMALE, AgeGroup.AGE_70),
  W75(Gender.FEMALE, AgeGroup.AGE_75),
  W80(Gender.FEMALE, AgeGroup.AGE_80);

  private final Gender gender;
  private final AgeGroup ageGroup;

  AgeGenderGroup(Gender gender, AgeGroup ageGroup) {
    this.gender = gender;
    this.ageGroup = ageGroup;
  }

  public Gender gender() {
    return gender;
  }

  public AgeGroup ageGroup() {
    return ageGroup;
  }

  /**
   * Обозначение группы в листе ранга: пол и возраст, например «М21А» или «Ж18».
   */
  public String label() {
    return gender.label() + ageGroup.label();
  }

  /**
   * Находит группу по обозначению листа ранга («М21А») или по латинскому имени из файлов прежних версий («M21A»).
   *
   * @throws IllegalArgumentException если группа с таким обозначением не найдена
   */
  public static AgeGenderGroup ofLabel(String text) {
    return Arrays.stream(values())
        .filter(group -> group.label().equals(text) || group.name().equals(text))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Неизвестная возрастная группа «" + text + "»"));
  }

  public int age() {
    return ageGroup.age();
  }

  /**
   * Особые группы 21А (Ж21А, М21А): ранг берётся только из таблицы, Rсор не рассчитывается.
   */
  public boolean isSpecialTwentyOneA() {
    return this == W21A || this == M21A;
  }
}
